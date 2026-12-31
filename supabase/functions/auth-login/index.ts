import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2";

const PBKDF2_ITERATIONS = 120_000;
const MAX_PBKDF2_ITERATIONS = 1_000_000;
const SALT_BYTES = 16;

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

function hexToBytes(hex: string): Uint8Array | null {
  if (!hex || hex.length % 2 !== 0) return null;
  const out = new Uint8Array(hex.length / 2);
  for (let i = 0; i < out.length; i++) {
    const byteStr = hex.slice(i * 2, i * 2 + 2);
    if (!/^[0-9a-fA-F]{2}$/.test(byteStr)) return null;
    out[i] = parseInt(byteStr, 16);
  }
  return out;
}

function constantTimeEqual(a: Uint8Array, b: Uint8Array): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) {
    diff |= a[i] ^ b[i];
  }
  return diff === 0;
}

async function pbkdf2Bytes(plain: string, salt: Uint8Array, iterations: number): Promise<Uint8Array> {
  const keyMaterial = await crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(plain),
    "PBKDF2",
    false,
    ["deriveBits"],
  );
  const derived = await crypto.subtle.deriveBits(
    { name: "PBKDF2", salt, iterations, hash: "SHA-256" },
    keyMaterial,
    256,
  );
  return new Uint8Array(derived);
}

async function hashPasswordV3(plain: string): Promise<string> {
  const salt = crypto.getRandomValues(new Uint8Array(SALT_BYTES));
  const hash = await pbkdf2Bytes(plain, salt, PBKDF2_ITERATIONS);
  return `v3:${PBKDF2_ITERATIONS}:${bytesToHex(salt)}:${bytesToHex(hash)}`;
}

async function verifyLegacyPassword(plain: string, stored: string): Promise<boolean> {
  if (!plain || !stored) return false;
  if (stored.startsWith("v3:")) {
    const parts = stored.split(":");
    if (parts.length !== 4) return false;
    const iterations = Number(parts[1]);
    if (!Number.isInteger(iterations) || iterations <= 0 || iterations > MAX_PBKDF2_ITERATIONS) {
      return false;
    }
    const saltBytes = hexToBytes(parts[2]);
    const expectedBytes = hexToBytes(parts[3]);
    if (!saltBytes || !expectedBytes || expectedBytes.length !== 32) return false;
    const computed = await pbkdf2Bytes(plain, saltBytes, iterations);
    return constantTimeEqual(computed, expectedBytes);
  }
  if (stored.startsWith("v2:")) {
    const parts = stored.split(":");
    if (parts.length !== 3) return false;
    const saltHex = parts[1];
    const expectedBytes = hexToBytes(parts[2]);
    if (!expectedBytes) return false;
    // Matches Android UserAccountStore: hashes UTF-8 bytes of saltHex followed by plain
    const input = new TextEncoder().encode(saltHex + plain);
    const computed = new Uint8Array(await crypto.subtle.digest("SHA-256", input));
    return constantTimeEqual(computed, expectedBytes);
  }
  if (stored.startsWith("sha256:")) {
    const expectedBytes = hexToBytes(stored.slice("sha256:".length));
    if (!expectedBytes) return false;
    const input = new TextEncoder().encode(plain);
    const computed = new Uint8Array(await crypto.subtle.digest("SHA-256", input));
    return constantTimeEqual(computed, expectedBytes);
  }
  return false;
}

const SHOP_OWNER_PHONE_TABLES = [
  "users",
  "transactions",
  "transaction_line_items",
  "expenses",
  "products",
  "parties",
  "payments",
  "deliveries",
  "delivery_line_items",
  "audit_log",
  "crash_reports",
];

// deno-lint-ignore no-explicit-any
async function backfillLegacyTenantData(adminClient: any, ownerPhone: string, tenantUid: string) {
  for (const table of SHOP_OWNER_PHONE_TABLES) {
    const { error } = await adminClient
      .from(table)
      .update({ owner_uid: tenantUid })
      .eq("owner_phone", ownerPhone)
      .is("owner_uid", null);
    if (error) {
      console.error(`backfill ${table} error:`, error.message);
    }
  }

  for (const table of ["subscriptions", "support_tickets"]) {
    const { error } = await adminClient
      .from(table)
      .update({ owner_uid: tenantUid })
      .eq("user_phone", ownerPhone)
      .is("owner_uid", null);
    if (error) {
      console.error(`backfill ${table} error:`, error.message);
    }
  }

  const { data: tickets } = await adminClient
    .from("support_tickets")
    .select("id")
    .eq("owner_uid", tenantUid);

  if (tickets && tickets.length > 0) {
    // deno-lint-ignore no-explicit-any
    const ticketIds = tickets.map((t: any) => t.id);
    const { error } = await adminClient
      .from("support_messages")
      .update({ owner_uid: tenantUid })
      .in("ticket_id", ticketIds)
      .is("owner_uid", null);
    if (error) {
      console.error("backfill support_messages error:", error.message);
    }
  }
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

  let body: { phone?: string; password?: string };
  try {
    body = await req.json();
  } catch {
    return jsonResponse({ error: "طلب غير صالح" }, 400);
  }

  const phone = (body.phone ?? "").trim();
  const password = body.password ?? "";
  if (!phone || !password) {
    return jsonResponse({ error: "أدخل رقم الهاتف وكلمة المرور" }, 400);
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

  const internalEmail = `phone_${phone}@cigshop.app`;

  // Step A: Standard Supabase Auth login
  const { data: initialSignIn, error: signInErr } = await anonClient.auth.signInWithPassword({
    email: internalEmail,
    password,
  });

  if (!signInErr && initialSignIn.session && initialSignIn.user) {
    const authUser = initialSignIn.user;
    const tenantUid = String(authUser.app_metadata?.tenant_uid || authUser.id);

    const { data: userRow, error: userErr } = await adminClient
      .from("users")
      .select("id, name, phone, password, role, owner_phone, owner_uid, auth_uid")
      .eq("phone", phone)
      .eq("owner_uid", tenantUid)
      .maybeSingle();

    if (userErr) {
      return jsonResponse({ error: "تعذر تحميل بيانات الحساب" }, 500);
    }
    if (!userRow) {
      return jsonResponse({ error: "تم حذف هذا الحساب. تواصل مع المسؤول." }, 403);
    }

    const { data: shopUsers } = await adminClient
      .from("users")
      .select("id, name, phone, password, role, owner_phone")
      .eq("owner_uid", tenantUid);

    return jsonResponse({
      access_token: initialSignIn.session.access_token,
      refresh_token: initialSignIn.session.refresh_token,
      expires_in: initialSignIn.session.expires_in,
      expires_at: initialSignIn.session.expires_at,
      tenant_uid: tenantUid,
      auth_uid: authUser.id,
      owner_phone: String(userRow.owner_phone ?? ""),
      user: sanitizeUser(userRow),
      shop_users: (shopUsers ?? []).map(sanitizeUser),
    });
  }

  // Step B: Legacy user migration fallback (when auth_uid is NULL)
  const { data: legacyUser, error: legacyErr } = await adminClient
    .from("users")
    .select("id, name, phone, password, role, owner_phone, owner_uid, auth_uid")
    .eq("phone", phone)
    .maybeSingle();

  if (legacyErr || !legacyUser || legacyUser.auth_uid) {
    return jsonResponse({ error: "رقم الهاتف أو كلمة المرور غير صحيحة" }, 401);
  }

  const validLegacy = await verifyLegacyPassword(password, String(legacyUser.password ?? ""));
  if (!validLegacy) {
    return jsonResponse({ error: "رقم الهاتف أو كلمة المرور غير صحيحة" }, 401);
  }

  const ownerPhone = String(legacyUser.owner_phone || legacyUser.phone);
  const isOwner = legacyUser.phone === ownerPhone || legacyUser.role === "سوبر أدمن";
  let tenantUid: string | null = legacyUser.owner_uid ? String(legacyUser.owner_uid) : null;

  if (!tenantUid && !isOwner) {
    const { data: ownerRow } = await adminClient
      .from("users")
      .select("owner_uid")
      .eq("phone", ownerPhone)
      .maybeSingle();

    if (ownerRow?.owner_uid) {
      tenantUid = String(ownerRow.owner_uid);
    } else {
      return jsonResponse(
        { error: "يرجى تسجيل دخول صاحب المحل أولاً لتفعيل المزامنة السحابية" },
        409,
      );
    }
  }

  const { data: created, error: createErr } = await adminClient.auth.admin.createUser({
    email: internalEmail,
    password,
    email_confirm: true,
    user_metadata: { name: String(legacyUser.name ?? ""), phone },
  });

  if (createErr || !created.user) {
    console.error("legacy auth createUser failed:", createErr?.message);
    return jsonResponse({ error: "رقم الهاتف أو كلمة المرور غير صحيحة" }, 401);
  }

  const createdUid = created.user.id;
  if (!tenantUid) {
    tenantUid = createdUid;
  }

  try {
    const { error: metaErr } = await adminClient.auth.admin.updateUserById(createdUid, {
      app_metadata: {
        tenant_uid: tenantUid,
        owner_phone: ownerPhone,
        phone,
        role: String(legacyUser.role ?? "مشاهد"),
      },
    });
    if (metaErr) throw new Error(`updateUserById failed: ${metaErr.message}`);

    if (isOwner) {
      await backfillLegacyTenantData(adminClient, ownerPhone, tenantUid);
    }

    const upgradedHash = await hashPasswordV3(password);
    const { error: upgradeErr } = await adminClient
      .from("users")
      .update({
        auth_uid: createdUid,
        owner_uid: tenantUid,
        owner_phone: ownerPhone,
        password: upgradedHash,
      })
      .eq("owner_phone", String(legacyUser.owner_phone ?? ""))
      .eq("id", String(legacyUser.id));

    if (upgradeErr) throw new Error(`upgrade user failed: ${upgradeErr.message}`);

    const { data: migratedSignIn, error: migratedSignInErr } = await anonClient.auth
      .signInWithPassword({ email: internalEmail, password });
    if (migratedSignInErr || !migratedSignIn.session) {
      throw new Error(`post-migration signIn failed: ${migratedSignInErr?.message ?? "no session"}`);
    }

    const { data: shopUsers } = await adminClient
      .from("users")
      .select("id, name, phone, password, role, owner_phone")
      .eq("owner_uid", tenantUid);

    const responseUser = sanitizeUser({
      ...legacyUser,
      owner_phone: ownerPhone,
      password: upgradedHash,
    });

    return jsonResponse({
      access_token: migratedSignIn.session.access_token,
      refresh_token: migratedSignIn.session.refresh_token,
      expires_in: migratedSignIn.session.expires_in,
      expires_at: migratedSignIn.session.expires_at,
      tenant_uid: tenantUid,
      auth_uid: createdUid,
      owner_phone: ownerPhone,
      user: responseUser,
      shop_users: (shopUsers ?? []).map(sanitizeUser),
    });
  } catch (err) {
    console.error("legacy migration rollback:", err);
    await adminClient.auth.admin.deleteUser(createdUid);
    return jsonResponse({ error: "فشل ترحيل الحساب — حاول مجدداً" }, 500);
  }
});
