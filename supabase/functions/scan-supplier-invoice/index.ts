import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2";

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

const MAX_BASE64_LENGTH = 8_000_000; // ~6MB binary image

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }
  if (req.method !== "POST") {
    return jsonResponse({ error: "Method not allowed" }, 405);
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY") ?? "";
  if (!supabaseUrl || !anonKey) {
    return jsonResponse({ error: "إعدادات الخادم غير مكتملة" }, 500);
  }

  const authHeader = req.headers.get("Authorization") ?? "";
  if (!authHeader.startsWith("Bearer ")) {
    return jsonResponse({ error: "يرجى تسجيل الدخول أولاً" }, 401);
  }

  const callerClient = createClient(supabaseUrl, anonKey, {
    global: { headers: { Authorization: authHeader } },
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const { data: userData, error: userErr } = await callerClient.auth.getUser();
  if (userErr || !userData.user) {
    return jsonResponse({ error: "انتهت الجلسة — يرجى تسجيل الدخول مجدداً" }, 401);
  }

  const geminiApiKey = Deno.env.get("GEMINI_API_KEY") ?? "";
  if (!geminiApiKey) {
    return jsonResponse(
      {
        error: "ميزة المسح بالذكاء الاصطناعي غير مفعّلة بعد. أضف السر GEMINI_API_KEY في إعدادات Edge Functions على Supabase.",
        missing_secret: "GEMINI_API_KEY",
      },
      503,
    );
  }

  let body: { image_base64?: string; mime_type?: string };
  try {
    body = await req.json();
  } catch {
    return jsonResponse({ error: "طلب غير صالح" }, 400);
  }

  const imageBase64 = (body.image_base64 ?? "").trim();
  const mimeType = (body.mime_type ?? "image/jpeg").trim() || "image/jpeg";
  if (!imageBase64) {
    return jsonResponse({ error: "يرجى إرسال صورة الفاتورة" }, 400);
  }
  if (imageBase64.length > MAX_BASE64_LENGTH) {
    return jsonResponse({ error: "حجم الصورة كبير جداً (الحد الأقصى 6 ميجابايت)" }, 413);
  }

  const prompt = [
    "استخرج بيانات فاتورة المورد من هذه الصورة بدقة وأعد النتيجة بصيغة JSON فقط بدون أي نص إضافي.",
    "إذا كان أي حقل غير واضح استخدم نصاً فارغاً أو 0.",
    "العملة المفضلة: ILS أو USD أو JOD أو EUR.",
    "الشكل المطلوب:",
    "{",
    '  "supplier_name": "string",',
    '  "invoice_number": "string",',
    '  "invoice_date": "dd/MM/yyyy",',
    '  "currency_code": "ILS|USD|JOD|EUR",',
    '  "total_amount": 0,',
    '  "items": [',
    '    { "name": "string", "quantity": 1, "unit_price": 0, "line_total": 0, "barcode": "" }',
    "  ]",
    "}",
  ].join("\n");

  const geminiUrl = `https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=${encodeURIComponent(geminiApiKey)}`;
  const geminiRes = await fetch(geminiUrl, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      contents: [
        {
          parts: [
            { text: prompt },
            { inline_data: { mime_type: mimeType, data: imageBase64 } },
          ],
        },
      ],
      generationConfig: {
        responseMimeType: "application/json",
        temperature: 0.1,
      },
    }),
  });

  if (!geminiRes.ok) {
    const errText = await geminiRes.text().catch(() => "");
    console.error("Gemini API error:", geminiRes.status, errText.slice(0, 300));
    return jsonResponse({ error: "تعذر قراءة الفاتورة عبر خدمة الذكاء الاصطناعي" }, 502);
  }

  const geminiJson = await geminiRes.json();
  const rawText = geminiJson?.candidates?.[0]?.content?.parts?.[0]?.text ?? "";
  if (!rawText) {
    return jsonResponse({ error: "لم يتم استخراج أي بيانات من الصورة" }, 422);
  }

  let parsed: Record<string, unknown>;
  try {
    parsed = JSON.parse(rawText);
  } catch {
    return jsonResponse({ error: "تعذر تفسير استجابة الذكاء الاصطناعي" }, 422);
  }

  return jsonResponse({
    ok: true,
    invoice: parsed,
  });
});
