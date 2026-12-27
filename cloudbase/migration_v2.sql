-- 代码货架后台 v2：公网用户统计、设备指纹、GitHub 绑定、管理员配置、审计和多标识封禁。
ALTER TABLE public.gh_users ADD COLUMN IF NOT EXISTS github_id text NOT NULL DEFAULT '';
ALTER TABLE public.gh_users ADD COLUMN IF NOT EXISTS device_fingerprint text NOT NULL DEFAULT '';
CREATE TABLE IF NOT EXISTS public.gh_admin_config (
  id text PRIMARY KEY,
  github_login text NOT NULL DEFAULT '',
  github_id text NOT NULL DEFAULT '',
  uid text NOT NULL DEFAULT '',
  fingerprint text NOT NULL DEFAULT '',
  updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE IF NOT EXISTS public.gh_github_bindings (
  uid text NOT NULL,
  github_id text NOT NULL,
  github_login text NOT NULL DEFAULT '',
  seen_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (uid, github_id)
);
CREATE TABLE IF NOT EXISTS public.gh_audit_logs (
  id bigserial PRIMARY KEY,
  at timestamptz NOT NULL DEFAULT now(),
  admin_login text NOT NULL DEFAULT '',
  action text NOT NULL DEFAULT '',
  target_code text NOT NULL DEFAULT '',
  detail jsonb NOT NULL DEFAULT '{}'::jsonb
);
ALTER TABLE public.gh_admin_config ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.gh_github_bindings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.gh_audit_logs ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON TABLE public.gh_admin_config FROM PUBLIC, anon, authenticated;
REVOKE ALL ON TABLE public.gh_github_bindings FROM PUBLIC, anon, authenticated;
REVOKE ALL ON TABLE public.gh_audit_logs FROM PUBLIC, anon, authenticated;
GRANT ALL ON TABLE public.gh_admin_config TO service_role;
GRANT ALL ON TABLE public.gh_github_bindings TO service_role;
GRANT ALL ON TABLE public.gh_audit_logs TO service_role;

INSERT INTO public.gh_admin_config(id, github_login, github_id, uid, fingerprint)
VALUES('primary','moshengdeni','369652829','d9bc66ec0cf14c438ed12348772aac74','')
ON CONFLICT (id) DO UPDATE SET
  github_login = EXCLUDED.github_login,
  github_id = EXCLUDED.github_id,
  uid = EXCLUDED.uid,
  updated_at = now();
UPDATE public.gh_users SET github_id = '369652829' WHERE uid = 'd9bc66ec0cf14c438ed12348772aac74' AND github_id = '';

DROP FUNCTION IF EXISTS public.gh_heartbeat(text, text);
DROP FUNCTION IF EXISTS public.gh_heartbeat(text, text, text);
CREATE FUNCTION public.gh_heartbeat(p_install text, p_version text DEFAULT '', p_fingerprint text DEFAULT '')
RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  v_uid text := trim(coalesce(p_install, ''));
  v_day date := (now() at time zone 'Asia/Shanghai')::date;
  v_code text; v_priv text; v_days integer; v_login text; v_github_id text; v_fp text;
  v_fp_new text := lower(trim(coalesce(p_fingerprint, '')));
  v_banned boolean; v_today integer; v_total integer; v_arr jsonb; v_inserted integer;
BEGIN
  IF v_uid !~ '^[A-Za-z0-9_-]{8,80}$' THEN RAISE EXCEPTION 'bad_install_id'; END IF;
  IF v_fp_new !~ '^[0-9a-f]{32,128}$' THEN v_fp_new := ''; END IF;
  SELECT code, privilege, days_online, github_login, github_id, device_fingerprint
    INTO v_code, v_priv, v_days, v_login, v_github_id, v_fp
    FROM gh_users WHERE uid = v_uid;
  IF NOT FOUND THEN
    FOR i IN 1..12 LOOP
      v_code := 'GH-' || upper(substr(md5(random()::text || v_uid || clock_timestamp()::text), 1, 6));
      BEGIN
        INSERT INTO gh_users(uid, code, first_seen, last_seen, days_online, banned, privilege, app_version, github_login, github_id, device_fingerprint)
        VALUES(v_uid, v_code, now(), now(), 0, false, 'normal', coalesce(p_version, ''), '', '', v_fp_new)
        RETURNING code, privilege, days_online, github_login, github_id, device_fingerprint
          INTO v_code, v_priv, v_days, v_login, v_github_id, v_fp;
        EXIT;
      EXCEPTION WHEN unique_violation THEN
        IF i = 12 THEN RAISE; END IF;
      END;
    END LOOP;
  ELSE
    UPDATE gh_users SET last_seen = now(), app_version = coalesce(p_version, ''),
      device_fingerprint = CASE WHEN v_fp_new <> '' THEN v_fp_new ELSE device_fingerprint END
      WHERE uid = v_uid;
    v_fp := CASE WHEN v_fp_new <> '' THEN v_fp_new ELSE v_fp END;
  END IF;
  INSERT INTO gh_daily_active(day, uid) VALUES(v_day, v_uid) ON CONFLICT DO NOTHING;
  GET DIAGNOSTICS v_inserted = ROW_COUNT;
  IF v_inserted > 0 THEN
    UPDATE gh_users SET days_online = days_online + 1 WHERE uid = v_uid RETURNING days_online INTO v_days;
  END IF;
  -- 按设备安装 ID、GitHub ID、硬件指纹任意一项命中封禁记录即停用。
  SELECT EXISTS (SELECT 1 FROM gh_users u WHERE u.banned AND (
    u.uid = v_uid OR (v_github_id <> '' AND u.github_id = v_github_id)
    OR (v_github_id <> '' AND EXISTS (SELECT 1 FROM gh_github_bindings b JOIN gh_users x ON x.uid=b.uid WHERE b.github_id=v_github_id AND x.banned))
    OR (v_fp <> '' AND u.device_fingerprint = v_fp)
  )) INTO v_banned;
  DELETE FROM gh_daily_active WHERE day < v_day - 30;
  SELECT count(*) INTO v_today FROM gh_daily_active a WHERE a.day = v_day;
  SELECT count(*) INTO v_total FROM gh_users;
  SELECT jsonb_agg(jsonb_build_object('day', d::text, 'count', c) ORDER BY d) INTO v_arr FROM (
    SELECT gs::date AS d, (SELECT count(*) FROM gh_daily_active a WHERE a.day = gs::date) AS c
    FROM generate_series(v_day - 6, v_day, interval '1 day') gs
  ) x;
  RETURN jsonb_build_object('code', v_code, 'banned', v_banned, 'privilege', v_priv,
    'days_online', v_days, 'today_online', v_today, 'total_users', v_total + 369,
    'days', coalesce(v_arr, '[]'::jsonb), 'github_login', coalesce(v_login, ''),
    'github_id', coalesce(v_github_id, ''));
END;
$$;
REVOKE ALL ON FUNCTION public.gh_heartbeat(text, text, text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.gh_heartbeat(text, text, text) TO anon, authenticated, service_role;

CREATE OR REPLACE FUNCTION public.gh_bind_github(p_install text, p_github_id text, p_github_login text)
RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE v_uid text := trim(coalesce(p_install, '')); v_id text := trim(coalesce(p_github_id, ''));
  v_login text := trim(coalesce(p_github_login, ''));
BEGIN
  IF v_uid = '' OR v_id = '' THEN RETURN jsonb_build_object('error','bad_binding'); END IF;
  UPDATE gh_users SET github_id = v_id, github_login = v_login, last_seen = now() WHERE uid = v_uid;
  IF NOT FOUND THEN RETURN jsonb_build_object('error','not_found'); END IF;
  INSERT INTO gh_github_bindings(uid, github_id, github_login, seen_at)
  VALUES(v_uid, v_id, v_login, now())
  ON CONFLICT (uid, github_id) DO UPDATE SET github_login = EXCLUDED.github_login, seen_at = now();
  RETURN jsonb_build_object('ok', true, 'github_login', v_login, 'github_id', v_id);
END;
$$;
REVOKE ALL ON FUNCTION public.gh_bind_github(text, text, text) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.gh_bind_github(text, text, text) TO service_role;

CREATE OR REPLACE FUNCTION public.gh_admin_config()
RETURNS jsonb LANGUAGE sql SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce(to_jsonb(c), '{}'::jsonb) FROM gh_admin_config c WHERE id = 'primary';
$$;
REVOKE ALL ON FUNCTION public.gh_admin_config() FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.gh_admin_config() TO service_role;

CREATE OR REPLACE FUNCTION public.gh_admin_set_device(p_login text, p_github_id text, p_uid text, p_fingerprint text)
RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE v_fp text := lower(trim(coalesce(p_fingerprint, '')));
BEGIN
  IF v_fp !~ '^[0-9a-f]{32,128}$' THEN RETURN jsonb_build_object('error','bad_fingerprint'); END IF;
  UPDATE gh_admin_config SET uid = trim(p_uid), fingerprint = v_fp, updated_at = now()
    WHERE id = 'primary' AND github_login = p_login AND github_id = trim(p_github_id);
  IF NOT FOUND THEN RETURN jsonb_build_object('error','not_primary_admin'); END IF;
  RETURN jsonb_build_object('ok', true);
END;
$$;
REVOKE ALL ON FUNCTION public.gh_admin_set_device(text, text, text, text) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.gh_admin_set_device(text, text, text, text) TO service_role;

CREATE OR REPLACE FUNCTION public.gh_admin_stats()
RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE v_day date := (now() at time zone 'Asia/Shanghai')::date;
  v_today integer; v_total integer; v_week integer; v_arr jsonb;
BEGIN
  DELETE FROM gh_daily_active WHERE day < v_day - 30;
  SELECT count(*) INTO v_today FROM gh_daily_active WHERE day = v_day;
  SELECT count(*) INTO v_total FROM gh_users;
  SELECT count(DISTINCT uid) INTO v_week FROM gh_daily_active WHERE day >= v_day - 6;
  SELECT jsonb_agg(jsonb_build_object('day', d::text, 'count', c) ORDER BY d) INTO v_arr FROM (
    SELECT gs::date AS d, (SELECT count(*) FROM gh_daily_active a WHERE a.day = gs::date) AS c
    FROM generate_series(v_day - 6, v_day, interval '1 day') gs
  ) x;
  RETURN jsonb_build_object('today_online', v_today, 'online_7d_unique', v_week,
    'total_users', v_total + 369, 'days', coalesce(v_arr, '[]'::jsonb));
END;
$$;
REVOKE ALL ON FUNCTION public.gh_admin_stats() FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.gh_admin_stats() TO service_role;

DROP FUNCTION IF EXISTS public.gh_admin_users(text);
DROP FUNCTION IF EXISTS public.gh_admin_users(text, integer, integer);
CREATE FUNCTION public.gh_admin_users(p_q text DEFAULT '', p_limit integer DEFAULT 50, p_offset integer DEFAULT 0)
RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE v_arr jsonb; v_total integer; v_q text := trim(coalesce(p_q, '')); v_lim integer := greatest(1, least(200, coalesce(p_limit, 50)));
  v_off integer := greatest(0, coalesce(p_offset, 0));
BEGIN
  SELECT count(*) INTO v_total FROM gh_users u WHERE v_q = '' OR
    (u.code || ' ' || u.github_login || ' ' || u.github_id || ' ' || u.privilege || ' ' || u.note || ' ' || u.app_version) ILIKE '%' || v_q || '%';
  SELECT coalesce(jsonb_agg(row_to_json(x)), '[]'::jsonb) INTO v_arr FROM (
    SELECT code, privilege, banned, note, first_seen, last_seen, days_online, app_version, github_login, github_id, device_fingerprint
    FROM gh_users u WHERE v_q = '' OR
      (u.code || ' ' || u.github_login || ' ' || u.github_id || ' ' || u.privilege || ' ' || u.note || ' ' || u.app_version) ILIKE '%' || v_q || '%'
    ORDER BY CASE privilege WHEN 'admin' THEN 0 WHEN 'vip' THEN 1 ELSE 2 END, last_seen DESC
    LIMIT v_lim OFFSET v_off
  ) x;
  RETURN jsonb_build_object('users', v_arr, 'total', v_total, 'limit', v_lim, 'offset', v_off);
END;
$$;
REVOKE ALL ON FUNCTION public.gh_admin_users(text, integer, integer) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.gh_admin_users(text, integer, integer) TO service_role;

CREATE OR REPLACE FUNCTION public.gh_admin_impact(p_code text)
RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE v_uid text; v_gid text; v_fp text; v_count integer; v_codes jsonb;
BEGIN
  SELECT uid, coalesce(github_id,''), coalesce(device_fingerprint,'') INTO v_uid, v_gid, v_fp
    FROM gh_users WHERE code = upper(trim(coalesce(p_code, '')));
  IF NOT FOUND THEN RETURN jsonb_build_object('error','not_found'); END IF;
  SELECT count(*), coalesce(jsonb_agg(code ORDER BY code), '[]'::jsonb) INTO v_count, v_codes FROM (
    SELECT DISTINCT code FROM gh_users WHERE uid = v_uid
      OR (v_gid <> '' AND github_id = v_gid) OR (v_fp <> '' AND device_fingerprint = v_fp)
      OR (v_gid <> '' AND uid IN (SELECT uid FROM gh_github_bindings WHERE github_id = v_gid))
  ) x;
  RETURN jsonb_build_object('count', v_count, 'codes', v_codes);
END;
$$;
REVOKE ALL ON FUNCTION public.gh_admin_impact(text) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.gh_admin_impact(text) TO service_role;

CREATE OR REPLACE FUNCTION public.gh_admin_ban(p_code text, p_banned boolean)
RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE v_uid text; v_gid text; v_fp text; v_count integer;
BEGIN
  SELECT uid, coalesce(github_id,''), coalesce(device_fingerprint,'') INTO v_uid, v_gid, v_fp
    FROM gh_users WHERE code = upper(trim(coalesce(p_code, '')));
  IF NOT FOUND THEN RETURN jsonb_build_object('error','not_found'); END IF;
  IF p_banned AND EXISTS (SELECT 1 FROM gh_users WHERE privilege = 'admin' AND (
      uid = v_uid OR (v_gid <> '' AND github_id = v_gid) OR (v_fp <> '' AND device_fingerprint = v_fp)
      OR (v_gid <> '' AND uid IN (SELECT uid FROM gh_github_bindings WHERE github_id = v_gid)))) THEN
    RETURN jsonb_build_object('error','cannot_ban_admin');
  END IF;
  UPDATE gh_users SET banned = p_banned WHERE uid = v_uid
    OR (v_gid <> '' AND github_id = v_gid) OR (v_fp <> '' AND device_fingerprint = v_fp)
    OR (v_gid <> '' AND uid IN (SELECT uid FROM gh_github_bindings WHERE github_id = v_gid));
  GET DIAGNOSTICS v_count = ROW_COUNT;
  RETURN jsonb_build_object('ok', true, 'count', v_count, 'banned', p_banned);
END;
$$;
REVOKE ALL ON FUNCTION public.gh_admin_ban(text, boolean) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.gh_admin_ban(text, boolean) TO service_role;

CREATE OR REPLACE FUNCTION public.gh_admin_update(
  p_code text, p_banned boolean DEFAULT NULL, p_privilege text DEFAULT NULL, p_new_code text DEFAULT NULL)
RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE v_uid text; v_nc text; v_old_priv text; v_priv text := lower(coalesce(p_privilege, ''));
  v_primary text; v_gid text; v_fp text;
BEGIN
  SELECT uid, privilege, coalesce(github_id,''), coalesce(device_fingerprint,'') INTO v_uid, v_old_priv, v_gid, v_fp
    FROM gh_users WHERE code = upper(trim(coalesce(p_code, '')));
  IF NOT FOUND THEN RETURN jsonb_build_object('error','not_found'); END IF;
  IF p_banned IS TRUE AND (v_old_priv = 'admin' OR EXISTS (SELECT 1 FROM gh_users WHERE privilege = 'admin' AND (
      uid = v_uid OR (v_gid <> '' AND github_id = v_gid) OR (v_fp <> '' AND device_fingerprint = v_fp)))) THEN
    RETURN jsonb_build_object('error','cannot_ban_admin');
  END IF;
  IF p_privilege IS NOT NULL AND v_priv NOT IN ('normal','vip','admin') THEN RETURN jsonb_build_object('error','bad_privilege'); END IF;
  SELECT uid INTO v_primary FROM gh_admin_config WHERE id = 'primary';
  IF p_privilege IS NOT NULL AND v_priv = 'admin' AND v_primary IS DISTINCT FROM v_uid THEN
    RETURN jsonb_build_object('error','single_admin');
  END IF;
  IF p_privilege IS NOT NULL AND v_old_priv = 'admin' AND v_priv <> 'admin' THEN
    RETURN jsonb_build_object('error','cannot_demote_admin');
  END IF;
  v_nc := nullif(upper(trim(coalesce(p_new_code, ''))), '');
  IF v_nc IS NOT NULL AND EXISTS (SELECT 1 FROM gh_users WHERE code = v_nc AND uid <> v_uid) THEN
    RETURN jsonb_build_object('error','code_taken');
  END IF;
  BEGIN
    UPDATE gh_users SET banned = CASE WHEN v_priv = 'admin' THEN false ELSE coalesce(p_banned, banned) END,
      privilege = coalesce(nullif(v_priv,''), privilege), code = coalesce(v_nc, code)
      WHERE uid = v_uid;
  EXCEPTION WHEN unique_violation THEN RETURN jsonb_build_object('error','code_taken');
  END;
  RETURN jsonb_build_object('ok', true);
END;
$$;
REVOKE ALL ON FUNCTION public.gh_admin_update(text, boolean, text, text) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.gh_admin_update(text, boolean, text, text) TO service_role;

CREATE OR REPLACE FUNCTION public.gh_audit_log(p_admin text, p_action text, p_code text, p_detail jsonb DEFAULT '{}'::jsonb)
RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  INSERT INTO gh_audit_logs(admin_login, action, target_code, detail)
  VALUES(coalesce(p_admin,''), coalesce(p_action,''), coalesce(p_code,''), coalesce(p_detail,'{}'::jsonb));
  DELETE FROM gh_audit_logs WHERE at < now() - interval '30 days';
  RETURN jsonb_build_object('ok', true);
END;
$$;
REVOKE ALL ON FUNCTION public.gh_audit_log(text, text, text, jsonb) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.gh_audit_log(text, text, text, jsonb) TO service_role;

