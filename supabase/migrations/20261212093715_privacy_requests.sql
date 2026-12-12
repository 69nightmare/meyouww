-- The web portal verifies the account's email before accepting a request.
create table private.privacy_requests (
  id uuid primary key default gen_random_uuid(),
  owner_id uuid not null references auth.users(id) on delete cascade,
  kind text not null check (kind in ('deletion','export','grievance')),
  note text not null check (char_length(note) <= 1000),
  created_at timestamptz not null default now(),
  closed_at timestamptz
);
alter table private.privacy_requests enable row level security;
revoke all on private.privacy_requests from public, anon, authenticated;
create unique index privacy_requests_open_idx on private.privacy_requests(owner_id,kind) where closed_at is null;

create function public.submit_privacy_request(p_kind text, p_note text default '')
returns uuid language plpgsql security definer set search_path = '' as $$
declare
  v_uid uuid := private.require_uid();
  v_receipt uuid;
begin
  if p_kind is null or p_kind not in ('deletion','export','grievance') or char_length(coalesce(p_note,'')) > 1000 then
    raise exception 'Invalid request';
  end if;
  perform 1 from auth.users where id = v_uid and email_confirmed_at is not null for update;
  if not found then raise exception 'Verify your email first'; end if;
  select id into v_receipt from private.privacy_requests where owner_id=v_uid and kind=p_kind and closed_at is null;
  if v_receipt is null then
    insert into private.privacy_requests(owner_id,kind,note) values(v_uid,p_kind,trim(coalesce(p_note,''))) returning id into v_receipt;
  end if;
  return v_receipt;
end;
$$;
revoke all on function public.submit_privacy_request(text,text) from public,anon;
grant execute on function public.submit_privacy_request(text,text) to authenticated;
