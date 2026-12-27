CREATE TABLE IF NOT EXISTS public.gh_users (
  uid text PRIMARY KEY,
  code text UNIQUE NOT NULL,
  first_seen timestamptz NOT NULL DEFAULT now(),
  last_seen timestamptz NOT NULL DEFAULT now(),
  days_online integer NOT NULL DEFAULT 0,
  banned boolean NOT NULL DEFAULT false,
  privilege text NOT NULL DEFAULT 'normal' CHECK (privilege IN ('normal','vip','admin')),
  note text NOT NULL DEFAULT '',
  app_version text NOT NULL DEFAULT '',
  github_login text NOT NULL DEFAULT ''
);
CREATE TABLE IF NOT EXISTS public.gh_daily_active (
  day date NOT NULL,
  uid text NOT NULL REFERENCES public.gh_users(uid) ON DELETE CASCADE,
  created_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (day, uid)
);
CREATE INDEX IF NOT EXISTS idx_gh_daily_day ON public.gh_daily_active(day);
ALTER TABLE public.gh_users ADD COLUMN IF NOT EXISTS github_login text NOT NULL DEFAULT '';
ALTER TABLE public.gh_users ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.gh_daily_active ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON TABLE public.gh_users FROM PUBLIC, anon, authenticated;
REVOKE ALL ON TABLE public.gh_daily_active FROM PUBLIC, anon, authenticated;
GRANT ALL ON TABLE public.gh_users TO service_role;
GRANT ALL ON TABLE public.gh_daily_active TO service_role;

CREATE OR REPLACE FUNCTION public.gh_heartbeat(p_install text, p_version text DEFAULT '')
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  v_uid text := trim(coalesce(p_install, ''));
  v_day date := (now() at time zone 'Asia/Shanghai')::date;
  v_code text; v_banned boolean; v_priv text; v_days integer;
  v_today integer; v_total integer; v_arr jsonb; v_inserted integer;
BEGIN
  IF v_uid !~ '^[A-Za-z0-9_-]{8,80}$' THEN RAISE EXCEPTION 'bad_install_id'; END IF;
  SELECT code, banned, privilege, days_online INTO v_code, v_banned, v_priv, v_days
    FROM gh_users WHERE uid = v_uid;
  IF NOT FOUND THEN
    FOR i IN 1..12 LOOP
      v_code := 'GH-' || upper(substr(md5(random()::text || v_uid || clock_timestamp()::text), 1, 6));
      BEGIN
        INSERT INTO gh_users(uid, code, first_seen, last_seen, days_online, banned, privilege, app_version)
        VALUES(v_uid, v_code, now(), now(), 0, false, 'normal', coalesce(p_version, ''))
        RETURNING code, banned, privilege, days_online INTO v_code, v_banned, v_priv, v_days;
        EXIT;
      EXCEPTION WHEN unique_violation THEN
        IF i = 12 THEN RAISE; END IF;
      END;
    END LOOP;
  ELSE
    UPDATE gh_users SET last_seen = now(), app_version = coalesce(p_version, '') WHERE uid = v_uid;
  END IF;
  INSERT INTO gh_daily_active(day, uid) VALUES(v_day, v_uid) ON CONFLICT DO NOTHING;
  GET DIAGNOSTICS v_inserted = ROW_COUNT;
  IF v_inserted > 0 THEN
    UPDATE gh_users SET days_online = days_online + 1 WHERE uid = v_uid RETURNING days_online INTO v_days;
  END IF;
  SELECT count(*) INTO v_today FROM gh_daily_active a JOIN gh_users u ON u.uid = a.uid
    WHERE a.day = v_day AND NOT u.banned;
  SELECT count(*) INTO v_total FROM gh_users;
  SELECT jsonb_agg(jsonb_build_object('day', d::text, 'count', c) ORDER BY d) INTO v_arr FROM (
    SELECT gs::date AS d,
      (SELECT count(*) FROM gh_daily_active a JOIN gh_users u ON u.uid = a.uid
       WHERE a.day = gs::date AND NOT u.banned) AS c
    FROM generate_series(v_day - 6, v_day, interval '1 day') gs
  ) x;
  RETURN jsonb_build_object(
    'code', v_code, 'banned', v_banned, 'privilege', v_priv,
    'days_online', v_days, 'today_online', v_today, 'total_users', v_total + 369,
    'github_login', coalesce((SELECT github_login FROM gh_users WHERE uid = v_uid), ''),
    'days', coalesce(v_arr, '[]'::jsonb)
  );
END;
$$;
REVOKE ALL ON FUNCTION public.gh_heartbeat(text, text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.gh_heartbeat(text, text) TO anon, authenticated, service_role;

CREATE OR REPLACE FUNCTION public.gh_admin_stats()
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  v_day date := (now() at time zone 'Asia/Shanghai')::date;
  v_today integer; v_total integer; v_week integer; v_arr jsonb;
BEGIN
  SELECT count(*) INTO v_today FROM gh_daily_active a JOIN gh_users u ON u.uid = a.uid
    WHERE a.day = v_day AND NOT u.banned;
  SELECT count(*) INTO v_total FROM gh_users;
  SELECT count(DISTINCT a.uid) INTO v_week FROM gh_daily_active a JOIN gh_users u ON u.uid = a.uid
    WHERE a.day >= v_day - 6 AND NOT u.banned;
  SELECT jsonb_agg(jsonb_build_object('day', d::text, 'count', c) ORDER BY d) INTO v_arr FROM (
    SELECT gs::date AS d,
      (SELECT count(*) FROM gh_daily_active a JOIN gh_users u ON u.uid = a.uid
       WHERE a.day = gs::date AND NOT u.banned) AS c
    FROM generate_series(v_day - 6, v_day, interval '1 day') gs
  ) x;
  RETURN jsonb_build_object(
    'today_online', v_today, 'online_7d_unique', v_week, 'total_users', v_total + 369,
    'days', coalesce(v_arr, '[]'::jsonb)
  );
END;
$$;
REVOKE ALL ON FUNCTION public.gh_admin_stats() FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.gh_admin_stats() TO service_role;

CREATE OR REPLACE FUNCTION public.gh_admin_users(p_q text DEFAULT '')
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE v_arr jsonb; v_like text := '%' || coalesce(p_q, '') || '%';
BEGIN
  SELECT coalesce(jsonb_agg(row_to_json(x)), '[]'::jsonb) INTO v_arr FROM (
    SELECT code, privilege, banned, note, first_seen, last_seen, days_online, app_version, github_login
    FROM gh_users
    WHERE coalesce(p_q, '') = '' OR code ILIKE v_like OR note ILIKE v_like
    ORDER BY last_seen DESC LIMIT 100
  ) x;
  RETURN jsonb_build_object('users', v_arr);
END;
$$;
REVOKE ALL ON FUNCTION public.gh_admin_users(text) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.gh_admin_users(text) TO service_role;

CREATE OR REPLACE FUNCTION public.gh_admin_update(
  p_code text,
  p_banned boolean DEFAULT NULL,
  p_privilege text DEFAULT NULL,
  p_new_code text DEFAULT NULL
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE v_uid text; v_nc text; v_old_priv text; v_priv text := lower(coalesce(p_privilege, ''));
BEGIN
  SELECT uid, privilege INTO v_uid, v_old_priv FROM gh_users WHERE code = upper(trim(coalesce(p_code, '')));
  IF NOT FOUND THEN RETURN jsonb_build_object('error', 'not_found'); END IF;
  IF p_banned IS TRUE AND v_old_priv = 'admin' THEN
    RETURN jsonb_build_object('error', 'cannot_ban_admin');
  END IF;
  IF p_privilege IS NOT NULL AND v_priv NOT IN ('normal','vip','admin') THEN
    RETURN jsonb_build_object('error', 'bad_privilege');
  END IF;
  v_nc := nullif(upper(trim(coalesce(p_new_code, ''))), '');
  IF v_nc IS NOT NULL THEN
    IF EXISTS (SELECT 1 FROM gh_users WHERE code = v_nc AND uid <> v_uid) THEN
      RETURN jsonb_build_object('error', 'code_taken');
    END IF;
  END IF;
  BEGIN
    UPDATE gh_users SET
      banned = CASE WHEN v_priv = 'admin' THEN false ELSE coalesce(p_banned, banned) END,
      privilege = coalesce(nullif(v_priv, ''), privilege),
      code = coalesce(v_nc, code)
    WHERE uid = v_uid;
  EXCEPTION WHEN unique_violation THEN
    RETURN jsonb_build_object('error', 'code_taken');
  END;
  RETURN jsonb_build_object('ok', true);
END;
$$;
REVOKE ALL ON FUNCTION public.gh_admin_update(text, boolean, text, text) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.gh_admin_update(text, boolean, text, text) TO service_role;

GRANT USAGE ON SCHEMA public TO anon, authenticated, service_role;
