export interface Env {
  DB: D1Database;
  OPENCULT_BYOD_TOKEN: string;
}

interface SyncBatchRequest {
  accountId: string;
  profiles?: Array<Record<string, unknown>>;
  devices?: Array<Record<string, unknown>>;
  measurements?: Array<Record<string, unknown>>;
  rawPackets?: Array<Record<string, unknown>>;
}

async function timingSafeBearerEquals(authHeader: string | null, expectedSecret: string): Promise<boolean> {
  if (!authHeader || !expectedSecret) return false;
  const prefix = "Bearer ";
  if (!authHeader.startsWith(prefix)) return false;
  const supplied = authHeader.slice(prefix.length).trim();
  if (!supplied) return false;

  const encoder = new TextEncoder();
  const aHash = await crypto.subtle.digest("SHA-256", encoder.encode(supplied));
  const bHash = await crypto.subtle.digest("SHA-256", encoder.encode(expectedSecret));
  const aView = new Uint8Array(aHash);
  const bView = new Uint8Array(bHash);
  let diff = 0;
  for (let i = 0; i < aView.length; i++) {
    diff |= aView[i] ^ bView[i];
  }
  return diff === 0;
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);
    if (url.pathname === "/health" && request.method === "GET") {
      return Response.json({ ok: true, backend: "cloudflare-d1-byod" });
    }

    const authorized = await timingSafeBearerEquals(
      request.headers.get("Authorization"),
      env.OPENCULT_BYOD_TOKEN,
    );
    if (!authorized) {
      return Response.json({ error: "Unauthorized" }, { status: 401 });
    }

    if (url.pathname === "/v1/sync/pull" && request.method === "GET") {
      const accountId = url.searchParams.get("accountId") ?? "local-owner";
      const sinceMs = Number(url.searchParams.get("sinceMs") ?? "0") || 0;

      const [profiles, devices, measurements] = await env.DB.batch([
        env.DB.prepare(
          "SELECT * FROM household_profiles WHERE account_id = ? AND updated_at_ms > ? ORDER BY updated_at_ms ASC LIMIT 500",
        ).bind(accountId, sinceMs),
        env.DB.prepare(
          "SELECT * FROM scale_devices WHERE account_id = ? AND updated_at_ms > ? ORDER BY updated_at_ms ASC LIMIT 500",
        ).bind(accountId, sinceMs),
        env.DB.prepare(
          "SELECT * FROM measurements WHERE account_id = ? AND updated_at_ms > ? ORDER BY updated_at_ms ASC LIMIT 500",
        ).bind(accountId, sinceMs),
      ]);

      return Response.json({
        profiles: profiles.results,
        scaleDevices: devices.results,
        measurements: measurements.results,
      });
    }

    if (url.pathname === "/v1/sync/push" && request.method === "POST") {
      const body = (await request.json()) as SyncBatchRequest;
      const accountId = typeof body.accountId === "string" && body.accountId ? body.accountId : "local-owner";
      const statements: D1PreparedStatement[] = [];

      for (const p of body.profiles ?? []) {
        statements.push(
          env.DB.prepare(
            `INSERT INTO household_profiles (
              id, account_id, display_name, avatar_color, biological_sex, birth_date, height_cm,
              activity_level, athlete_mode, auto_match_window_kg, target_weight_kg, target_body_fat_pct,
              is_primary_hc_user, sort_order, created_at_ms, updated_at_ms, deleted_at_ms
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(id) DO UPDATE SET
              display_name = excluded.display_name,
              avatar_color = excluded.avatar_color,
              biological_sex = excluded.biological_sex,
              birth_date = excluded.birth_date,
              height_cm = excluded.height_cm,
              activity_level = excluded.activity_level,
              athlete_mode = excluded.athlete_mode,
              auto_match_window_kg = excluded.auto_match_window_kg,
              target_weight_kg = excluded.target_weight_kg,
              target_body_fat_pct = excluded.target_body_fat_pct,
              is_primary_hc_user = excluded.is_primary_hc_user,
              sort_order = excluded.sort_order,
              updated_at_ms = excluded.updated_at_ms,
              deleted_at_ms = excluded.deleted_at_ms
            WHERE excluded.updated_at_ms >= household_profiles.updated_at_ms`,
          ).bind(
            p.id,
            accountId,
            p.displayName,
            p.avatarColor ?? "#2185F7",
            p.biologicalSex,
            p.birthDate,
            p.heightCm,
            p.activityLevel ?? "moderate",
            p.athleteMode ? 1 : 0,
            p.autoMatchWindowKg ?? 2.5,
            p.targetWeightKg ?? null,
            p.targetBodyFatPct ?? null,
            p.isPrimaryHcUser ? 1 : 0,
            p.sortOrder ?? 0,
            p.createdAtMs,
            p.updatedAtMs,
            p.deletedAtMs ?? null,
          ),
        );
      }

      for (const m of body.measurements ?? []) {
        statements.push(
          env.DB.prepare(
            `INSERT INTO measurements (
              id, account_id, profile_id, scale_device_id, measured_at_ms, local_date, source,
              assignment_state, weight_kg, heart_rate_bpm, impedance_50khz_ohm, impedance_high_ohm,
              metrics_json, provenance_json, notes, mutation_id, created_at_ms, updated_at_ms, deleted_at_ms
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(id) DO UPDATE SET
              profile_id = excluded.profile_id,
              assignment_state = excluded.assignment_state,
              metrics_json = excluded.metrics_json,
              provenance_json = excluded.provenance_json,
              notes = excluded.notes,
              mutation_id = excluded.mutation_id,
              updated_at_ms = excluded.updated_at_ms,
              deleted_at_ms = excluded.deleted_at_ms
            WHERE excluded.updated_at_ms >= measurements.updated_at_ms`,
          ).bind(
            m.id,
            accountId,
            m.profileId,
            m.scaleDeviceId ?? null,
            m.measuredAtMs,
            m.localDate,
            m.source,
            m.assignmentState ?? "confirmed",
            m.weightKg,
            m.heartRateBpm ?? null,
            m.impedance50KhzOhm ?? null,
            m.impedanceHighOhm ?? null,
            m.metricsJson ?? "{}",
            m.provenanceJson ?? "{}",
            m.notes ?? null,
            m.mutationId,
            m.createdAtMs,
            m.updatedAtMs,
            m.deletedAtMs ?? null,
          ),
        );
      }

      if (statements.length > 0) {
        await env.DB.batch(statements);
      }
      return Response.json({ ok: true, applied: statements.length });
    }

    return Response.json({ error: "Not found" }, { status: 404 });
  },
};
