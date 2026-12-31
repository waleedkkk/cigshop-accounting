import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2";

const PBKDF2_ITERATIONS = 120_000;
const SALT_BYTES = 16;
const PHONE_REGEX = /^0\d{9}$/;
const MANAGER_ROLES = new Set(["سوبر أدمن", "مدير"]);
const ALLOWED_ROLES = new Set(["مدير", "محاسب", "بائع", "مشاهد"]);

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
};

function jsonResponse(body: Record<string, unknown>, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });
}

function bytesToHex(bytes: Uint8Array): string {
  return Array.from(bytes, (b) => b.toString(16).padStart(2, "0")).join("");
}

async function hashPasswordV3(plain: string): Promise<string> {
  const salt = crypto.getRandomValues(new Uint8Array(SALT_BYTES));
  const keyMaterial = await crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(plain),
    "PBKDF2",
    false,
    ["deriveBits"],
  );
  const derived = await crypto.subtle.deriveBits(
    { name: "PBKDF2", salt, iterations: PBKDF2_ITERATIONS, hash: "SHA-256" },
    keyMaterial,
    256,
  );
  return `v3:${PBKDF2_ITERATIONS}:${bytesToHex(salt)}:${bytesToHex(new Uint8Array(derived))}`;
}

function isHashedPassword(pw: string): boolean {
  return pw.startsWith("v3:") || pw.startsWith("v2:") || pw.startsWith("sha256:");
}

function sanitizeUser(row: Record<string, unknown>) {
  return {
    id: String(row.id ?? ""),
    name: String(row.name ?? ""),
    phone: String(row.phone ?? ""),
    password: String(row.password ?? ""),
    role: String(row.role ?? "مشاهد"),
    owner_phone: String(row.owner_phone ?? ""),
  };
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }
  if (req.method !== "POST") {
    return jsonResponse({ error: "Method not allowed" }, 405);
  }

  const authHeader = req.headers.get("Authorization") ?? "";
  const jwt = authHeader.startsWith("Bearer ") ? authHeader.slice(7).trim() : "";
  if (!jwt) {
    return jsonResponse({ error: "غير مصرح" }, 401);
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY") ?? "";
  if (!supabaseUrl || !serviceRoleKey || !anonKey) {
    return jsonResponse({ error: "إعدادات الخادم غير مكتملة" }, 500);
  }

  const adminClient = createClient(supabaseUrl, serviceRoleKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const anonClient = createClient(supabaseUrl, anonKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });

  const { data: callerAuth, error: callerAuthErr } = await adminClient.auth.getUser(jwt);
  if (callerAuthErr || !callerAuth.user) {
    return jsonResponse({ error: "جلسة غير صالحة" }, 401);
  }

  const callerAuthUid = callerAuth.user.id;
  const tenantUid = String(callerAuth.user.app_metadata?.tenant_uid || callerAuthUid);

  // Authoritative lookup from public.users so role demotions take effect immediately
  const { data: callerRow, error: callerRowErr } = await adminClient
    .from("users")
    .select("id, name, phone, role, owner_phone, owner_uid, auth_uid")
    .eq("auth_uid", callerAuthUid)
    .eq("owner_uid", tenantUid)
    .maybeSingle();

  if (callerRowErr || !callerRow) {
    return jsonResponse({ error: "المستخدم غير موجود أو تم حذفه" }, 403);
  }

  const callerRole = String(callerRow.role ?? "مشاهد");
  const ownerPhone = String(callerRow.owner_phone ?? "");
  const callerPhone = String(callerRow.phone ?? "");
  const isManager = MANAGER_ROLES.has(callerRole);
  const isSuperAdmin = callerRole === "سوبر أدمن";

  let body: {
    action?: string;
    id?: string;
    name?: string;
    phone?: string;
    password?: string;
    role?: string;
    oldPassword?: string;
    newPassword?: string;
  };
  try {
    body = await req.json();
  } catch {
    return jsonResponse({ error: "طلب غير صالح" }, 400);
  }

  const action = (body.action ?? "").trim();

  if (action === "add") {
    if (!isManager) {
      return jsonResponse({ error: "لا تملك صلاحية إضافة موظفين" }, 403);
    }
    const name = (body.name ?? "").trim();
    const phone = (body.phone ?? "").trim();
    const password = body.password ?? "";
    const role = (body.role ?? "بائع").trim();

    if (!name) return jsonResponse({ error: "أدخل الاسم" }, 400);
    if (!PHONE_REGEX.test(phone)) {
      return jsonResponse({ error: "رقم الهاتف يجب أن يكون 10 أرقام ويبدأ بـ 0" }, 400);
    }
    if (password.length < 6) {
      return jsonResponse({ error: "كلمة المرور يجب أن تكون 6 أحرف على الأقل" }, 400);
    }
    if (!ALLOWED_ROLES.has(role) || (!isSuperAdmin && role === "مدير")) {
      return jsonResponse({ error: "صلاحية غير مسموح بتعيينها" }, 403);
    }

    const { data: dup } = await adminClient
      .from("users")
      .select("id")
      .eq("phone", phone)
      .limit(1);
    if (dup && dup.length > 0) {
      return jsonResponse({ error: "رقم الهاتف مستخدم مسبقاً" }, 409);
    }

    // Determine non-colliding ID within this shop
    const { data: shopUsers } = await adminClient
      .from("users")
      .select("id")
      .eq("owner_phone", ownerPhone);
    const existingIds = new Set((shopUsers ?? []).map((u) => String(u.id)));
    const requestedId = (body.id ?? "").trim();
    const maxId = (shopUsers ?? []).reduce((max, u) => {
      const n = parseInt(String(u.id), 10);
      return Number.isFinite(n) && n > max ? n : max;
    }, 0);
    const staffId = requestedId && !existingIds.has(requestedId) ? requestedId : String(maxId + 1);

    const internalEmail = `phone_${phone}@cigshop.app`;
    const { data: created, error: createErr } = await adminClient.auth.admin.createUser({
      email: internalEmail,
      password,
      email_confirm: true,
      user_metadata: { name, phone },
    });
    if (createErr || !created.user) {
      const isDup = createErr?.message?.toLowerCase().includes("already");
      return jsonResponse({ error: isDup ? "رقم الهاتف مستخدم مسبقاً" : "فشل إنشاء حساب الموظف" }, isDup ? 409 : 500);
    }

    const staffAuthUid = created.user.id;
    try {
      const { error: metaErr } = await adminClient.auth.admin.updateUserById(staffAuthUid, {
        app_metadata: { tenant_uid: tenantUid, owner_phone: ownerPhone, phone, role },
      });
      if (metaErr) throw new Error(metaErr.message);

      const passwordHash = await hashPasswordV3(password);
      const userRow = {
        id: staffId,
        name,
        phone,
        password: passwordHash,
        role,
        owner_phone: ownerPhone,
        owner_uid: tenantUid,
        auth_uid: staffAuthUid,
      };
      const { error: insertErr } = await adminClient.from("users").insert(userRow);
      if (insertErr) throw new Error(insertErr.message);

      return jsonResponse({ ok: true, user: sanitizeUser(userRow) });
    } catch (err) {
      console.error("manage-staff add rollback:", err);
      await adminClient.auth.admin.deleteUser(staffAuthUid);
      return jsonResponse({ error: "فشل حفظ بيانات الموظف" }, 500);
    }
  }

  if (action === "update") {
    const targetId = (body.id ?? "").trim();
    if (!targetId) return jsonResponse({ error: "معرف المستخدم مفقود" }, 400);

    const { data: target, error: targetErr } = await adminClient
      .from("users")
      .select("id, name, phone, password, role, owner_phone, owner_uid, auth_uid")
      .eq("owner_uid", tenantUid)
      .eq("id", targetId)
      .maybeSingle();

    if (targetErr || !target) {
      return jsonResponse({ error: "المستخدم غير موجود" }, 404);
    }

    const isSelf = target.auth_uid === callerAuthUid;
    if (!isManager && !isSelf) {
      return jsonResponse({ error: "لا تملك صلاحية تعديل هذا المستخدم" }, 403);
    }
    if (!isSuperAdmin && target.role === "سوبر أدمن" && !isSelf) {
      return jsonResponse({ error: "لا يمكن تعديل حساب صاحب المحل" }, 403);
    }

    const newName = (body.name ?? String(target.name ?? "")).trim();
    if (!newName) return jsonResponse({ error: "أدخل الاسم" }, 400);

    // Self-updates by non-managers may only edit name
    let newPhone = String(target.phone ?? "");
    let newRole = String(target.role ?? "مشاهد");
    const rawPassword = body.password ?? "";

    if (isManager && !isSelf) {
      newPhone = (body.phone ?? newPhone).trim();
      if (!PHONE_REGEX.test(newPhone)) {
        return jsonResponse({ error: "رقم الهاتف يجب أن يكون 10 أرقام ويبدأ بـ 0" }, 400);
      }
      if (newPhone !== target.phone) {
        const { data: dup } = await adminClient
          .from("users")
          .select("id")
          .eq("phone", newPhone)
          .limit(1);
        if (dup && dup.length > 0) {
          return jsonResponse({ error: "رقم الهاتف مستخدم مسبقاً" }, 409);
        }
      }
      const requestedRole = (body.role ?? newRole).trim();
      if (target.role !== "سوبر أدمن") {
        if (!ALLOWED_ROLES.has(requestedRole) || (!isSuperAdmin && requestedRole === "مدير")) {
          return jsonResponse({ error: "صلاحية غير مسموح بتعيينها" }, 403);
        }
        newRole = requestedRole;
      }
    } else if (isSelf && isSuperAdmin && body.role && body.role.trim() === "سوبر أدمن") {
      newRole = "سوبر أدمن";
    }

    const hasNewPlainPassword = rawPassword.length > 0 && !isHashedPassword(rawPassword);

    if (hasNewPlainPassword && !isManager) {
      return jsonResponse({ error: "استخدم تغيير كلمة المرور لتعديل كلمة مرورك" }, 403);
    }
    if (hasNewPlainPassword && rawPassword.length < 6) {
      return jsonResponse({ error: "كلمة المرور يجب أن تكون 6 أحرف على الأقل" }, 400);
    }

    let targetAuthUid: string | null = target.auth_uid ? String(target.auth_uid) : null;
    const newInternalEmail = `phone_${newPhone}@cigshop.app`;
    let newPasswordHash = String(target.password ?? "");

    if (targetAuthUid) {
      const updateAuthPayload: Record<string, unknown> = {
        email: newInternalEmail,
        email_confirm: true,
        user_metadata: { name: newName, phone: newPhone },
        app_metadata: { tenant_uid: tenantUid, owner_phone: ownerPhone, phone: newPhone, role: newRole },
      };
      if (hasNewPlainPassword) {
        updateAuthPayload.password = rawPassword;
        newPasswordHash = await hashPasswordV3(rawPassword);
      }
      const { error: authUpdateErr } = await adminClient.auth.admin.updateUserById(
        targetAuthUid,
        updateAuthPayload,
      );
      if (authUpdateErr) {
        return jsonResponse({ error: "فشل تحديث بيانات الدخول" }, 500);
      }
    } else if (hasNewPlainPassword) {
      const { data: created, error: createErr } = await adminClient.auth.admin.createUser({
        email: newInternalEmail,
        password: rawPassword,
        email_confirm: true,
        user_metadata: { name: newName, phone: newPhone },
      });
      if (createErr || !created.user) {
        return jsonResponse({ error: "فشل إنشاء حساب الدخول للموظف" }, 500);
      }
      targetAuthUid = created.user.id;
      await adminClient.auth.admin.updateUserById(targetAuthUid, {
        app_metadata: { tenant_uid: tenantUid, owner_phone: ownerPhone, phone: newPhone, role: newRole },
      });
      newPasswordHash = await hashPasswordV3(rawPassword);
    }

    const updatedFields = {
      name: newName,
      phone: newPhone,
      password: newPasswordHash,
      role: newRole,
      auth_uid: targetAuthUid,
    };

    const { error: dbErr } = await adminClient
      .from("users")
      .update(updatedFields)
      .eq("owner_uid", tenantUid)
      .eq("id", targetId);

    if (dbErr) {
      return jsonResponse({ error: "فشل تحديث بيانات المستخدم" }, 500);
    }

    return jsonResponse({
      ok: true,
      user: sanitizeUser({ ...target, ...updatedFields }),
    });
  }

  if (action === "delete") {
    if (!isManager) {
      return jsonResponse({ error: "لا تملك صلاحية حذف المستخدمين" }, 403);
    }
    const targetId = (body.id ?? "").trim();
    if (!targetId) return jsonResponse({ error: "معرف المستخدم مفقود" }, 400);

    const { data: target, error: targetErr } = await adminClient
      .from("users")
      .select("id, role, auth_uid")
      .eq("owner_uid", tenantUid)
      .eq("id", targetId)
      .maybeSingle();

    if (targetErr || !target) {
      return jsonResponse({ error: "المستخدم غير موجود" }, 404);
    }
    if (target.auth_uid === callerAuthUid) {
      return jsonResponse({ error: "لا يمكنك حذف حسابك الحالي" }, 400);
    }
    if (target.role === "سوبر أدمن") {
      return jsonResponse({ error: "لا يمكن حذف حساب صاحب المحل" }, 403);
    }

    const { error: delErr } = await adminClient
      .from("users")
      .delete()
      .eq("owner_uid", tenantUid)
      .eq("id", targetId);

    if (delErr) {
      return jsonResponse({ error: "فشل حذف المستخدم" }, 500);
    }

    if (target.auth_uid) {
      await adminClient.auth.admin.deleteUser(String(target.auth_uid));
    }

    return jsonResponse({ ok: true });
  }

  if (action === "change_own_password") {
    const oldPassword = body.oldPassword ?? "";
    const newPassword = body.newPassword ?? "";
    if (!oldPassword) {
      return jsonResponse({ error: "أدخل كلمة المرور الحالية" }, 400);
    }
    if (newPassword.length < 6) {
      return jsonResponse({ error: "كلمة المرور الجديدة يجب أن تكون 6 أحرف على الأقل" }, 400);
    }

    const callerEmail = `phone_${callerPhone}@cigshop.app`;
    const { error: verifyErr } = await anonClient.auth.signInWithPassword({
      email: callerEmail,
      password: oldPassword,
    });
    if (verifyErr) {
      return jsonResponse({ error: "كلمة المرور الحالية غير صحيحة" }, 401);
    }

    const { error: updateErr } = await adminClient.auth.admin.updateUserById(callerAuthUid, {
      password: newPassword,
    });
    if (updateErr) {
      return jsonResponse({ error: "فشل تغيير كلمة المرور" }, 500);
    }

    const newHash = await hashPasswordV3(newPassword);
    await adminClient
      .from("users")
      .update({ password: newHash })
      .eq("auth_uid", callerAuthUid)
      .eq("owner_uid", tenantUid);

    const { data: freshSession, error: freshErr } = await anonClient.auth.signInWithPassword({
      email: callerEmail,
      password: newPassword,
    });
    if (freshErr || !freshSession.session) {
      return jsonResponse({ error: "تم تغيير كلمة المرور، يرجى إعادة تسجيل الدخول" }, 500);
    }

    return jsonResponse({
      ok: true,
      access_token: freshSession.session.access_token,
      refresh_token: freshSession.session.refresh_token,
      expires_in: freshSession.session.expires_in,
      expires_at: freshSession.session.expires_at,
      tenant_uid: tenantUid,
      auth_uid: callerAuthUid,
      owner_phone: ownerPhone,
      user: sanitizeUser({ ...callerRow, password: newHash }),
    });
  }

  return jsonResponse({ error: "إجراء غير مدعوم" }, 400);
});
