-- All of someone's devices ring. If one answers and another says no a moment later, the no must not end the call.
-- "decline" counts only while it still rings for this person; "end" stays what it was.
do $do$
declare
  src text := pg_get_functiondef('call_api.call_command(text,uuid,uuid,jsonb)'::regprocedure);
  was constant text := 'elsif op in (''end'',''fail'') then';
begin
  if position(was in src) = 0 then raise exception 'call_command is not what this expects'; end if;
  execute replace(src, was, 'elsif op=''decline'' and mine.status=''joined'' then
    return ''{"state":"taken"}'';
  elsif op in (''end'',''fail'',''decline'') then');
end $do$;
