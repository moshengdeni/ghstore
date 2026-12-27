CREATE TABLE IF NOT EXISTS public.gh_messages (
  id bigserial PRIMARY KEY,
  uid text NOT NULL,
  title text NOT NULL DEFAULT '管理员通知',
  body text NOT NULL DEFAULT '',
  sender text NOT NULL DEFAULT 'admin',
  reply_to bigint,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS gh_messages_uid_idx ON public.gh_messages(uid, id);
ALTER TABLE public.gh_messages ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON TABLE public.gh_messages FROM PUBLIC, anon, authenticated;
GRANT ALL ON TABLE public.gh_messages TO service_role;

CREATE OR REPLACE FUNCTION public.gh_messages_fetch(p_install text)
RETURNS jsonb LANGUAGE sql SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce(jsonb_agg(jsonb_build_object(
    'id', m.id, 'title', m.title, 'body', m.body, 'sender', m.sender,
    'reply_to', m.reply_to, 'created_at', m.created_at) ORDER BY m.id), '[]'::jsonb)
  FROM gh_messages m WHERE m.uid = trim(coalesce(p_install, ''));
$$;
REVOKE ALL ON FUNCTION public.gh_messages_fetch(text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.gh_messages_fetch(text) TO anon, authenticated, service_role;

CREATE OR REPLACE FUNCTION public.gh_message_reply(p_install text, p_id bigint, p_body text)
RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE v_uid text := trim(coalesce(p_install, '')); v_id bigint; v_body text := trim(coalesce(p_body, ''));
BEGIN
  IF v_uid = '' OR v_body = '' OR length(v_body) > 2000 THEN RETURN jsonb_build_object('error','bad_message'); END IF;
  IF NOT EXISTS (SELECT 1 FROM gh_messages WHERE id = p_id AND uid = v_uid) THEN
    RETURN jsonb_build_object('error','not_found');
  END IF;
  INSERT INTO gh_messages(uid, title, body, sender, reply_to) VALUES(v_uid, '用户回复', v_body, 'user', p_id)
  RETURNING id INTO v_id;
  RETURN jsonb_build_object('ok', true, 'id', v_id);
END;
$$;
REVOKE ALL ON FUNCTION public.gh_message_reply(text, bigint, text) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.gh_message_reply(text, bigint, text) TO anon, authenticated, service_role;

CREATE OR REPLACE FUNCTION public.gh_admin_send_message(p_code text, p_body text)
RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE v_uid text; v_body text := trim(coalesce(p_body, '')); v_id bigint;
BEGIN
  IF v_body = '' OR length(v_body) > 2000 THEN RETURN jsonb_build_object('error','bad_message'); END IF;
  SELECT uid INTO v_uid FROM gh_users WHERE code = upper(trim(coalesce(p_code, '')));
  IF NOT FOUND THEN RETURN jsonb_build_object('error','not_found'); END IF;
  INSERT INTO gh_messages(uid, title, body, sender, reply_to) VALUES(v_uid, '管理员通知', v_body, 'admin', NULL)
  RETURNING id INTO v_id;
  RETURN jsonb_build_object('ok', true, 'id', v_id);
END;
$$;
REVOKE ALL ON FUNCTION public.gh_admin_send_message(text, text) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.gh_admin_send_message(text, text) TO service_role;
