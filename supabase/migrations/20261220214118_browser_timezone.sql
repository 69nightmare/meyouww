-- Match the time zone used by create_event and create_alarm. Only expose the caller's own setting.
create function public.web_timezone() returns text language sql stable security definer
set search_path='' as $$ select private.user_timezone(private.require_uid()) $$;
revoke all on function public.web_timezone() from public,anon;
grant execute on function public.web_timezone() to authenticated;
