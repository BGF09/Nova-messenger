-- NN Messenger core schema for Supabase PostgreSQL.
-- Apply this migration in the Supabase SQL Editor or with Supabase CLI.

begin;

create sequence if not exists public.nn_user_id_seq start with 2;

create table if not exists public.nn_profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  nn_id text not null unique check (nn_id ~ '^\+888 888 [0-9]{3} [0-9]{3}$'),
  username text not null unique check (username ~ '^[a-z0-9_]{3,24}$'),
  display_name text not null default 'Пользователь NN' check (char_length(display_name) between 2 and 48),
  avatar_url text,
  role text not null default 'user' check (role in ('user', 'admin', 'owner')),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

-- Real phone numbers are private and are never exposed via public profiles.
create table if not exists public.nn_private_accounts (
  user_id uuid primary key references auth.users(id) on delete cascade,
  phone_e164 text unique check (phone_e164 is null or phone_e164 ~ '^\+[1-9][0-9]{6,14}$'),
  created_at timestamptz not null default now()
);

create table if not exists public.nn_wallets (
  user_id uuid primary key references auth.users(id) on delete cascade,
  stars bigint not null default 0 check (stars >= 0),
  grams bigint not null default 0 check (grams >= 0),
  updated_at timestamptz not null default now()
);

create table if not exists public.nn_wallet_ledger (
  id bigint generated always as identity primary key,
  user_id uuid not null references auth.users(id) on delete cascade,
  stars_delta bigint not null default 0,
  grams_delta bigint not null default 0,
  reason text not null,
  reference_id uuid,
  created_at timestamptz not null default now(),
  check (stars_delta <> 0 or grams_delta <> 0)
);

create table if not exists public.nn_gifts_catalog (
  id text primary key,
  name text not null,
  emoji text not null,
  price_stars bigint not null check (price_stars > 0),
  rarity text not null,
  description text not null default '',
  active boolean not null default true
);

insert into public.nn_gifts_catalog (id, name, emoji, price_stars, rarity, description)
values
  ('mint_frog', 'Мятный лягушонок', '🐸', 240, 'Редкий', 'Плюшевый талисман NN.'),
  ('moon_lamp', 'Лунный фонарик', '🌙', 120, 'Обычный', 'Маленький свет для хорошего вечера.'),
  ('star_orbit', 'Звёздная орбита', '🪐', 360, 'Эпический', 'Планета на собственной орбите.'),
  ('golden_fox', 'Золотой лис', '🦊', 600, 'Легендарный', 'Редкий символ коллекции NN.'),
  ('paper_crane', 'Бумажный журавлик', '🕊️', 90, 'Обычный', 'Тёплое пожелание в одном подарке.'),
  ('aurora_box', 'Коробка северного сияния', '🎁', 480, 'Эпический', 'Подарок с переливами северного сияния.')
on conflict (id) do nothing;

create table if not exists public.nn_chats (
  id uuid primary key default gen_random_uuid(),
  title text not null default '' check (char_length(title) <= 80),
  chat_type text not null default 'direct' check (chat_type in ('direct', 'group', 'channel')),
  created_by uuid not null references auth.users(id) on delete restrict,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists public.nn_chat_members (
  chat_id uuid not null references public.nn_chats(id) on delete cascade,
  user_id uuid not null references auth.users(id) on delete cascade,
  member_role text not null default 'member' check (member_role in ('owner', 'admin', 'member')),
  joined_at timestamptz not null default now(),
  primary key (chat_id, user_id)
);

create table if not exists public.nn_messages (
  id uuid primary key default gen_random_uuid(),
  chat_id uuid not null references public.nn_chats(id) on delete cascade,
  sender_id uuid not null references auth.users(id) on delete restrict,
  body text not null check (char_length(body) between 1 and 4000),
  created_at timestamptz not null default now(),
  edited_at timestamptz
);

create index if not exists nn_messages_chat_created_idx
  on public.nn_messages(chat_id, created_at desc);
create index if not exists nn_chat_members_user_idx
  on public.nn_chat_members(user_id, chat_id);
create index if not exists nn_gift_ledger_user_idx
  on public.nn_wallet_ledger(user_id, created_at desc);

create table if not exists public.nn_gift_transfers (
  id uuid primary key default gen_random_uuid(),
  sender_id uuid not null references auth.users(id) on delete restrict,
  recipient_id uuid not null references auth.users(id) on delete restrict,
  gift_id text not null references public.nn_gifts_catalog(id),
  paid_stars bigint not null check (paid_stars > 0),
  created_at timestamptz not null default now(),
  check (sender_id <> recipient_id)
);

create table if not exists public.nn_gift_inventory (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  gift_transfer_id uuid not null unique references public.nn_gift_transfers(id) on delete cascade,
  gift_id text not null references public.nn_gifts_catalog(id),
  received_at timestamptz not null default now(),
  equipped boolean not null default false
);

-- Generate a virtual NN number for every new account. +888 888 000001 is reserved
-- for the project owner and is deliberately skipped by this sequence.
create or replace function public.nn_next_user_number()
returns text
language sql
security definer
set search_path = ''
as $$
  select '+888 888 ' || substr(v.number_text, 1, 3) || ' ' || substr(v.number_text, 4, 3)
  from (select lpad(nextval('public.nn_user_id_seq')::text, 6, '0') as number_text) v;
$$;

create or replace function public.nn_handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_username text;
  v_display_name text;
begin
  v_username := lower(regexp_replace(coalesce(new.raw_user_meta_data ->> 'username', ''), '[^a-zA-Z0-9_]', '', 'g'));
  if char_length(v_username) < 3 or char_length(v_username) > 24
     or exists (select 1 from public.nn_profiles p where p.username = v_username) then
    v_username := 'nn_' || substr(replace(new.id::text, '-', ''), 1, 12);
  end if;

  v_display_name := coalesce(nullif(trim(new.raw_user_meta_data ->> 'display_name'), ''), 'Пользователь NN');
  if char_length(v_display_name) < 2 then
    v_display_name := 'Пользователь NN';
  end if;
  v_display_name := left(v_display_name, 48);

  insert into public.nn_profiles (id, nn_id, username, display_name)
  values (new.id, public.nn_next_user_number(), v_username, v_display_name);

  insert into public.nn_private_accounts (user_id, phone_e164)
  values (new.id, new.phone)
  on conflict (user_id) do update set phone_e164 = excluded.phone;

  insert into public.nn_wallets (user_id) values (new.id)
  on conflict (user_id) do nothing;

  return new;
end;
$$;

drop trigger if exists nn_auth_user_created on auth.users;
create trigger nn_auth_user_created
  after insert on auth.users
  for each row execute procedure public.nn_handle_new_user();

create or replace function public.nn_is_chat_member(p_chat_id uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1 from public.nn_chat_members
    where chat_id = p_chat_id and user_id = auth.uid()
  );
$$;

create or replace function public.nn_create_chat(
  p_title text,
  p_chat_type text,
  p_member_ids uuid[] default '{}'
)
returns uuid
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_user_id uuid := auth.uid();
  v_chat_id uuid;
  v_member_id uuid;
  v_title text := coalesce(trim(p_title), '');
begin
  if v_user_id is null then raise exception 'Authentication required'; end if;
  if p_chat_type not in ('direct', 'group', 'channel') then raise exception 'Invalid chat type'; end if;
  if char_length(v_title) > 80 then raise exception 'Chat title is too long'; end if;
  if coalesce(array_length(p_member_ids, 1), 0) > 199 then raise exception 'Too many members'; end if;

  insert into public.nn_chats (title, chat_type, created_by)
  values (v_title, p_chat_type, v_user_id)
  returning id into v_chat_id;

  insert into public.nn_chat_members (chat_id, user_id, member_role)
  values (v_chat_id, v_user_id, 'owner');

  if p_member_ids is not null then
    foreach v_member_id in array p_member_ids loop
      if v_member_id is not null and v_member_id <> v_user_id then
        if not exists (select 1 from auth.users where id = v_member_id) then
          raise exception 'One of the selected users does not exist';
        end if;
        insert into public.nn_chat_members (chat_id, user_id)
        values (v_chat_id, v_member_id)
        on conflict (chat_id, user_id) do nothing;
      end if;
    end loop;
  end if;

  return v_chat_id;
end;
$$;

create or replace function public.nn_send_gift(p_recipient_id uuid, p_gift_id text)
returns uuid
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_sender_id uuid := auth.uid();
  v_price bigint;
  v_transfer_id uuid;
begin
  if v_sender_id is null then raise exception 'Authentication required'; end if;
  if p_recipient_id = v_sender_id then raise exception 'You cannot send a gift to yourself'; end if;
  if not exists (select 1 from auth.users where id = p_recipient_id) then
    raise exception 'Recipient does not exist';
  end if;

  select price_stars into v_price
  from public.nn_gifts_catalog
  where id = p_gift_id and active = true;
  if v_price is null then raise exception 'Gift is unavailable'; end if;

  perform 1 from public.nn_wallets where user_id = v_sender_id for update;
  if not found then raise exception 'Wallet not found'; end if;

  update public.nn_wallets
  set stars = stars - v_price, updated_at = now()
  where user_id = v_sender_id and stars >= v_price;
  if not found then raise exception 'Not enough NN Stars'; end if;

  insert into public.nn_gift_transfers (sender_id, recipient_id, gift_id, paid_stars)
  values (v_sender_id, p_recipient_id, p_gift_id, v_price)
  returning id into v_transfer_id;

  insert into public.nn_gift_inventory (user_id, gift_transfer_id, gift_id)
  values (p_recipient_id, v_transfer_id, p_gift_id);

  insert into public.nn_wallet_ledger (user_id, stars_delta, reason, reference_id)
  values (v_sender_id, -v_price, 'gift_sent', v_transfer_id);

  return v_transfer_id;
end;
$$;

create or replace function public.nn_owner_adjust_wallet(
  p_user_id uuid,
  p_stars_delta bigint,
  p_grams_delta bigint,
  p_reason text
)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_reference uuid := gen_random_uuid();
  v_role text;
begin
  select role into v_role from public.nn_profiles where id = auth.uid();
  if v_role <> 'owner' then raise exception 'Owner role required'; end if;
  if p_user_id is null or abs(coalesce(p_stars_delta, 0)) > 1000000
     or abs(coalesce(p_grams_delta, 0)) > 1000000 then
    raise exception 'Invalid wallet adjustment';
  end if;
  if coalesce(char_length(trim(p_reason)), 0) < 3 or char_length(p_reason) > 120 then
    raise exception 'A short reason is required';
  end if;

  update public.nn_wallets
  set stars = stars + p_stars_delta,
      grams = grams + p_grams_delta,
      updated_at = now()
  where user_id = p_user_id
    and stars + p_stars_delta >= 0
    and grams + p_grams_delta >= 0;
  if not found then raise exception 'Wallet not found or adjustment would make a balance negative'; end if;

  insert into public.nn_wallet_ledger(user_id, stars_delta, grams_delta, reason, reference_id)
  values (p_user_id, p_stars_delta, p_grams_delta, trim(p_reason), v_reference);
end;
$$;


create or replace function public.nn_owner_set_admin(p_user_id uuid, p_make_admin boolean)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_role text;
begin
  select role into v_role from public.nn_profiles where id = auth.uid();
  if v_role is distinct from 'owner' then raise exception 'Owner role required'; end if;
  if p_user_id is null or p_user_id = auth.uid() or p_make_admin is null then
    raise exception 'Invalid role change';
  end if;

  update public.nn_profiles
  set role = case when p_make_admin then 'admin' else 'user' end,
      updated_at = now()
  where id = p_user_id;
  if not found then raise exception 'User not found'; end if;
end;
$$;

-- Row Level Security: user-facing clients never receive database-owner privileges.
alter table public.nn_profiles enable row level security;
alter table public.nn_private_accounts enable row level security;
alter table public.nn_wallets enable row level security;
alter table public.nn_wallet_ledger enable row level security;
alter table public.nn_gifts_catalog enable row level security;
alter table public.nn_chats enable row level security;
alter table public.nn_chat_members enable row level security;
alter table public.nn_messages enable row level security;
alter table public.nn_gift_transfers enable row level security;
alter table public.nn_gift_inventory enable row level security;

drop policy if exists nn_profiles_read on public.nn_profiles;
create policy nn_profiles_read on public.nn_profiles
  for select to authenticated using (true);
drop policy if exists nn_profiles_update_self on public.nn_profiles;
create policy nn_profiles_update_self on public.nn_profiles
  for update to authenticated using (id = auth.uid()) with check (id = auth.uid());

drop policy if exists nn_wallets_read_self on public.nn_wallets;
create policy nn_wallets_read_self on public.nn_wallets
  for select to authenticated using (user_id = auth.uid());
drop policy if exists nn_ledger_read_self on public.nn_wallet_ledger;
create policy nn_ledger_read_self on public.nn_wallet_ledger
  for select to authenticated using (user_id = auth.uid());

drop policy if exists nn_gifts_catalog_read on public.nn_gifts_catalog;
create policy nn_gifts_catalog_read on public.nn_gifts_catalog
  for select to anon, authenticated using (active = true);

drop policy if exists nn_chats_read_member on public.nn_chats;
create policy nn_chats_read_member on public.nn_chats
  for select to authenticated using (public.nn_is_chat_member(id));
drop policy if exists nn_members_read_chat on public.nn_chat_members;
create policy nn_members_read_chat on public.nn_chat_members
  for select to authenticated using (public.nn_is_chat_member(chat_id));

drop policy if exists nn_messages_read_member on public.nn_messages;
create policy nn_messages_read_member on public.nn_messages
  for select to authenticated using (public.nn_is_chat_member(chat_id));
drop policy if exists nn_messages_insert_member on public.nn_messages;
create policy nn_messages_insert_member on public.nn_messages
  for insert to authenticated
  with check (sender_id = auth.uid() and public.nn_is_chat_member(chat_id));
drop policy if exists nn_messages_update_sender on public.nn_messages;
create policy nn_messages_update_sender on public.nn_messages
  for update to authenticated
  using (sender_id = auth.uid() and public.nn_is_chat_member(chat_id))
  with check (sender_id = auth.uid() and public.nn_is_chat_member(chat_id));

drop policy if exists nn_transfers_read_participant on public.nn_gift_transfers;
create policy nn_transfers_read_participant on public.nn_gift_transfers
  for select to authenticated
  using (sender_id = auth.uid() or recipient_id = auth.uid());

drop policy if exists nn_inventory_read_self on public.nn_gift_inventory;
create policy nn_inventory_read_self on public.nn_gift_inventory
  for select to authenticated using (user_id = auth.uid());

-- Explicit grants: do not grant clients access to private phone numbers, roles, IDs, or wallet writes.
revoke all on public.nn_profiles from anon, authenticated;
grant select on public.nn_profiles to authenticated;
grant update (username, display_name, avatar_url) on public.nn_profiles to authenticated;

revoke all on public.nn_private_accounts from anon, authenticated;
revoke all on public.nn_wallets from anon, authenticated;
grant select on public.nn_wallets to authenticated;

revoke all on public.nn_wallet_ledger from anon, authenticated;
grant select on public.nn_wallet_ledger to authenticated;

revoke all on public.nn_gifts_catalog from anon, authenticated;
grant select on public.nn_gifts_catalog to anon, authenticated;

revoke all on public.nn_chats from anon, authenticated;
grant select on public.nn_chats to authenticated;

revoke all on public.nn_chat_members from anon, authenticated;
grant select on public.nn_chat_members to authenticated;

revoke all on public.nn_messages from anon, authenticated;
grant select, insert on public.nn_messages to authenticated;
grant update (body, edited_at) on public.nn_messages to authenticated;

revoke all on public.nn_gift_transfers from anon, authenticated;
grant select on public.nn_gift_transfers to authenticated;

revoke all on public.nn_gift_inventory from anon, authenticated;
grant select on public.nn_gift_inventory to authenticated;

revoke all on function public.nn_next_user_number() from public, anon, authenticated;
revoke all on function public.nn_handle_new_user() from public, anon, authenticated;
revoke all on function public.nn_is_chat_member(uuid) from public, anon;
grant execute on function public.nn_is_chat_member(uuid) to authenticated;
revoke all on function public.nn_create_chat(text, text, uuid[]) from public, anon;
grant execute on function public.nn_create_chat(text, text, uuid[]) to authenticated;
revoke all on function public.nn_send_gift(uuid, text) from public, anon;
grant execute on function public.nn_send_gift(uuid, text) to authenticated;
revoke all on function public.nn_owner_adjust_wallet(uuid, bigint, bigint, text) from public, anon;
revoke all on function public.nn_owner_set_admin(uuid, boolean) from public, anon;
grant execute on function public.nn_owner_adjust_wallet(uuid, bigint, bigint, text) to authenticated;
grant execute on function public.nn_owner_set_admin(uuid, boolean) to authenticated;

-- Enable message changes for Supabase Realtime where the standard publication exists.
do $$
begin
  if exists (select 1 from pg_publication where pubname = 'supabase_realtime') then
    alter publication supabase_realtime add table public.nn_messages;
  end if;
exception
  when duplicate_object then null;
end
$$;

commit;
