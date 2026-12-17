-- Standalone alternative to server.py for a new Supabase project.
-- Do not apply the historical experimental migrations from 02_Source/supabase.
begin;
create schema if not exists holodos;
revoke all on schema holodos from public, anon, authenticated;
create table if not exists holodos.families (
 id uuid primary key default gen_random_uuid(),
 name text not null check(length(name) between 1 and 64),
 rev bigint not null default 0,
 data jsonb not null default '{"pantry":[],"shopping":[],"history":[]}'::jsonb
);
create table if not exists holodos.members (
 uid uuid primary key references auth.users on delete cascade,
 family uuid not null references holodos.families,
 role text not null check(role in ('OWNER','ADULT','CHILD'))
);
create index if not exists members_family on holodos.members(family);
create table if not exists holodos.invites (
 family uuid primary key references holodos.families,
 code_hash bytea unique not null, expires timestamptz not null
);
alter table holodos.families enable row level security;
alter table holodos.members enable row level security;
alter table holodos.invites enable row level security;

create or replace function public.holodos_sync(op text, p jsonb default '{}'::jsonb)
returns jsonb language plpgsql security definer set search_path = '' as $$
declare
 me uuid := auth.uid();
 fid uuid;
 myrole text;
 secret text;
 payload jsonb := p->'data';
begin
 if me is null then raise exception 'Требуется вход'; end if;
 select m.family,m.role into fid,myrole from holodos.members m where m.uid=me for update;
 if op in ('create','join') then
   if fid is not null then raise exception 'Вы уже в семье'; end if;
   if op='create' then
     insert into holodos.families(name) values(trim(p->>'name')) returning id into fid;
   else
     delete from holodos.invites where code_hash=sha256(convert_to(trim(p->>'code'),'UTF8'))
         and expires>now() returning family into fid;
     if fid is null then raise exception 'Код неверен или истёк'; end if;
   end if;
   insert into holodos.members values(me,fid,case when op='create' then 'OWNER' else 'ADULT' end);
 elsif op in ('invite','revoke','role') then
   if myrole is distinct from 'OWNER' then raise exception 'Только владелец семьи'; end if;
   if op='role' then
     update holodos.members set role=p->>'role' where family=fid and uid=(p->>'id')::uuid
       and role<>'OWNER' and p->>'role' in ('CHILD','ADULT');
     if not found then raise exception 'Недопустимая роль'; end if;
   else
     delete from holodos.invites where family=fid;
     if op='invite' then
       secret := replace(gen_random_uuid()::text||gen_random_uuid()::text,'-','');
       insert into holodos.invites values(fid,sha256(convert_to(secret,'UTF8')),now()+interval '24 hours');
       return jsonb_build_object('code',secret);
     end if;
   end if;
   return '{}'::jsonb;
 elsif op='save' then
   if fid is null or octet_length(p::text)>2000000 or
       jsonb_typeof(payload->'pantry') is distinct from 'array' or
       jsonb_typeof(payload->'shopping') is distinct from 'array' or
       jsonb_typeof(payload->'history') is distinct from 'array'
   then raise exception 'Недопустимые данные'; end if;
   update holodos.families set data=payload,rev=rev+1 where id=fid and rev=(p->>'rev')::bigint;
   if not found then return '{"conflict":true}'::jsonb; end if;
 elsif op is distinct from 'load' then raise exception 'Неизвестная операция';
 end if;
 if fid is null then return jsonb_build_object('uid',me); end if;
 return (select jsonb_build_object('uid',me,'name',f.name,'family',fid,'rev',f.rev,'data',f.data,
   'members',(select jsonb_agg(jsonb_build_object('id',m.uid,'role',m.role,
    'name',coalesce(nullif(left(u.raw_user_meta_data->>'display_name',50),''),'Участник')) order by m.uid)
    from holodos.members m join auth.users u on u.id=m.uid where m.family=fid))
   from holodos.families f where f.id=fid);
end $$;
revoke all on function public.holodos_sync(text,jsonb) from public, anon;
grant execute on function public.holodos_sync(text,jsonb) to authenticated;
commit;
