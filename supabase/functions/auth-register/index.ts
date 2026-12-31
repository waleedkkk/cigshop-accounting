import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2";

const PBKDF2_ITERATIONS = 120_000;
const SALT_BYTES = 16;
const PHONE_REGEX = /^0\d{9}$/;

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

function formatIsoDate(offsetDays = 0): string {
  const dt = new Date();
  dt.setUTCDate(dt.getUTCDate() + offsetDays);
  const dd = String(dt.getUTCDate()).padStart(2, "0");
  const mm = String(dt.getUTCMonth() + 1).padStart(2, "0");
  const yyyy = dt.getUTCFullYear();
  return `${yyyy}-${mm}-${dd}`;
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }
  if (req.method !== "POST") {
    return jsonResponse({ error: "Method not allowed" }, 405);
  }

  let body: { name?: string; phone?: string; password?: string };
  try {
    body = await req.json();
  } catch {
    return jsonResponse({ error: "طلب غير صالح" }, 400);
  }

  const name = (body.name ?? "").trim();
  const phone = (body.phone ?? "").trim();
  const password = body.password ?? "";

  if (!name) {
    return jsonResponse({ error: "أدخل الاسم" }, 400);
  }
  if (!PHONE_REGEX.test(phone)) {
    return jsonResponse({ error: "رقم الهاتف يجب أن يكون 10 أرقام ويبدأ بـ 0" }, 400);
  }
  if (password.length < 6) {
    return jsonResponse({ error: "كلمة المرور يجب أن تكون 6 أحرف على الأقل" }, 400);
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

  // Check if phone is already registered in public.users
  const { data: existingUsers, error: existingErr } = await adminClient
    .from("users")
    .select("id, phone")
    .eq("phone", phone)
    .limit(1);

  if (existingErr) {
    return jsonResponse({ error: "تعذر التحقق من رقم الهاتف" }, 500);
  }
  if (existingUsers && existingUsers.length > 0) {
    return jsonResponse({ error: "رقم الهاتف مسجل مسبقاً" }, 409);
  }

  const internalEmail = `phone_${phone}@cigshop.app`;
  const role = "سوبر أدمن";

  const { data: created, error: createErr } = await adminClient.auth.admin.createUser({
    email: internalEmail,
    password,
    email_confirm: true,
    user_metadata: { name, phone },
  });

  if (createErr || !created.user) {
    const msg = createErr?.message?.toLowerCase().includes("already")
      ? "رقم الهاتف مسجل مسبقاً"
      : "فشل إنشاء الحساب";
    return jsonResponse({ error: msg }, createErr?.message?.toLowerCase().includes("already") ? 409 : 500);
  }

  const uid = created.user.id;
  try {
    const { error: metaErr } = await adminClient.auth.admin.updateUserById(uid, {
      app_metadata: { tenant_uid: uid, owner_phone: phone, phone, role },
    });
    if (metaErr) throw new Error(`metadata update failed: ${metaErr.message}`);

    const passwordHash = await hashPasswordV3(password);
    const userRow = {
      id: "1",
      name,
      phone,
      password: passwordHash,
      role,
      owner_phone: phone,
      owner_uid: uid,
      auth_uid: uid,
    };

    const { error: insertUserErr } = await adminClient.from("users").insert(userRow);
    if (insertUserErr) {
      throw new Error(`insert user failed: ${insertUserErr.message}`);
    }

    // Ensure 14-day Pro trial subscription exists for this shop owner
    const { data: existingSubs, error: subCheckErr } = await adminClient
      .from("subscriptions")
      .select("id, owner_uid")
      .eq("user_phone", phone)
      .limit(1);

    if (subCheckErr) {
      throw new Error(`subscription check failed: ${subCheckErr.message}`);
    }

    if (existingSubs && existingSubs.length > 0) {
      if (!existingSubs[0].owner_uid) {
        await adminClient
          .from("subscriptions")
          .update({ owner_uid: uid })
          .eq("id", existingSubs[0].id);
      }
    } else {
      const { error: subInsertErr } = await adminClient.from("subscriptions").insert({
        user_phone: phone,
        user_name: name,
        plan: "pro",
        status: "active",
        payment_method: "trial",
        start_date: formatIsoDate(0),
        end_date: formatIsoDate(14),
        amount_paid: 0,
        currency: "ILS",
        notes: "فترة تجريبية مجانية (14 يوماً)",
        owner_uid: uid,
      });
      if (subInsertErr) {
        throw new Error(`subscription insert failed: ${subInsertErr.message}`);
      }
    }

    const { data: signInData, error: signInErr } = await anonClient.auth.signInWithPassword({
      email: internalEmail,
      password,
    });
    if (signInErr || !signInData.session) {
      throw new Error(`sign in failed: ${signInErr?.message ?? "no session"}`);
    }

    const responseUser = {
      id: userRow.id,
      name: userRow.name,
      phone: userRow.phone,
      password: userRow.password,
      role: userRow.role,
      owner_phone: userRow.owner_phone,
    };

    return jsonResponse({
      access_token: signInData.session.access_token,
      refresh_token: signInData.session.refresh_token,
      expires_in: signInData.session.expires_in,
      expires_at: signInData.session.expires_at,
      tenant_uid: uid,
      auth_uid: uid,
      owner_phone: phone,
      user: responseUser,
      shop_users: [responseUser],
    });
  } catch (err) {
    console.error("auth-register rollback:", err);
    await adminClient.from("users").delete().eq("owner_phone", phone).eq("id", "1");
    await adminClient.auth.admin.deleteUser(uid);
    return jsonResponse({ error: "فشل إنشاء الحساب — تحقق من الاتصال وحاول مجدداً" }, 500);
  }
});
