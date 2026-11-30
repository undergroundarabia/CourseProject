create extension if not exists pgcrypto;
create schema if not exists private;

create type public.app_role as enum ('user', 'admin');
create type public.family_role as enum ('owner', 'adult', 'child');

create table public.profiles (
    id uuid primary key references auth.users(id) on delete cascade,
    display_name text not null check (char_length(display_name) between 1 and 80),
    emoji text not null default '🧑',
    app_role public.app_role not null default 'user',
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create table public.households (
    id uuid primary key default gen_random_uuid(),
    name text not null check (char_length(name) between 1 and 100),
    owner_id uuid not null references public.profiles(id),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create table public.household_members (
    household_id uuid not null references public.households(id) on delete cascade,
    user_id uuid not null references public.profiles(id) on delete cascade,
    family_role public.family_role not null,
    joined_at timestamptz not null default now(),
    primary key (household_id, user_id)
);
create index household_members_user_id_idx on public.household_members(user_id);

create table public.catalog_products (
    id bigint primary key,
    name_ru text not null,
    name_en text not null,
    category text not null,
    base_unit text not null check (base_unit in ('GRAM', 'MILLILITER', 'PIECE')),
    grams_per_piece double precision,
    density_grams_per_milliliter double precision,
    active boolean not null default true,
    updated_at timestamptz not null default now()
);

create table public.pantry_batches (
    id uuid primary key default gen_random_uuid(),
    household_id uuid not null references public.households(id) on delete cascade,
    product_id bigint not null references public.catalog_products(id),
    quantity double precision not null check (quantity > 0),
    expires_on date not null,
    added_by uuid not null references public.profiles(id),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);
create index pantry_batches_household_idx on public.pantry_batches(household_id);
create index pantry_batches_expiry_idx on public.pantry_batches(household_id, expires_on);

create table public.shopping_items (
    household_id uuid not null references public.households(id) on delete cascade,
    product_id bigint not null references public.catalog_products(id),
    quantity double precision not null check (quantity > 0),
    checked boolean not null default false,
    updated_by uuid not null references public.profiles(id),
    updated_at timestamptz not null default now(),
    primary key (household_id, product_id)
);

create table public.family_history (
    id uuid primary key default gen_random_uuid(),
    household_id uuid not null references public.households(id) on delete cascade,
    actor_id uuid not null references public.profiles(id),
    action text not null,
    details text not null,
    created_at timestamptz not null default now()
);
create index family_history_household_idx on public.family_history(household_id, created_at desc);

create table public.family_invites (
    id uuid primary key default gen_random_uuid(),
    household_id uuid not null references public.households(id) on delete cascade,
    token_hash bytea not null unique,
    expires_at timestamptz not null,
    uses_left integer not null default 1 check (uses_left > 0),
    created_by uuid not null references public.profiles(id),
    created_at timestamptz not null default now()
);
create index family_invites_household_idx on public.family_invites(household_id);

create or replace function private.touch_updated_at()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
    new.updated_at = now();
    return new;
end;
$$;

create trigger profiles_touch_updated_at before update on public.profiles
for each row execute function private.touch_updated_at();
create trigger households_touch_updated_at before update on public.households
for each row execute function private.touch_updated_at();
create trigger pantry_batches_touch_updated_at before update on public.pantry_batches
for each row execute function private.touch_updated_at();
create trigger shopping_items_touch_updated_at before update on public.shopping_items
for each row execute function private.touch_updated_at();

create or replace function private.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
    insert into public.profiles(id, display_name, emoji)
    values (
        new.id,
        coalesce(nullif(new.raw_user_meta_data ->> 'display_name', ''), split_part(new.email, '@', 1), 'Пользователь'),
        coalesce(nullif(new.raw_user_meta_data ->> 'emoji', ''), '🧑')
    );
    return new;
end;
$$;

create trigger auth_user_created
after insert on auth.users
for each row execute function private.handle_new_user();

create or replace function private.is_admin()
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
    select exists (
        select 1 from public.profiles
        where id = (select auth.uid()) and app_role = 'admin'
    );
$$;

create or replace function private.family_role_for(target_household uuid)
returns public.family_role
language sql
stable
security definer
set search_path = ''
as $$
    select family_role from public.household_members
    where household_id = target_household and user_id = (select auth.uid())
$$;

create or replace function private.is_family_member(target_household uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
    select private.is_admin() or exists (
        select 1 from public.household_members
        where household_id = target_household and user_id = (select auth.uid())
    );
$$;

create or replace function private.can_edit_family(target_household uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
    select private.is_admin() or private.family_role_for(target_household) in ('owner', 'adult');
$$;

create or replace function private.is_family_owner(target_household uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
    select private.is_admin() or private.family_role_for(target_household) = 'owner';
$$;

create or replace function private.shares_family(target_user uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
    select private.is_admin() or target_user = (select auth.uid()) or exists (
        select 1
        from public.household_members mine
        join public.household_members theirs on theirs.household_id = mine.household_id
        where mine.user_id = (select auth.uid()) and theirs.user_id = target_user
    );
$$;

revoke all on schema private from public;
grant usage on schema private to authenticated;
revoke all on all functions in schema private from public;
grant execute on function private.is_admin() to authenticated;
grant execute on function private.family_role_for(uuid) to authenticated;
grant execute on function private.is_family_member(uuid) to authenticated;
grant execute on function private.can_edit_family(uuid) to authenticated;
grant execute on function private.is_family_owner(uuid) to authenticated;
grant execute on function private.shares_family(uuid) to authenticated;

alter table public.profiles enable row level security;
alter table public.households enable row level security;
alter table public.household_members enable row level security;
alter table public.catalog_products enable row level security;
alter table public.pantry_batches enable row level security;
alter table public.shopping_items enable row level security;
alter table public.family_history enable row level security;
alter table public.family_invites enable row level security;

revoke all on table public.profiles, public.households, public.household_members, public.catalog_products,
    public.pantry_batches, public.shopping_items, public.family_history, public.family_invites from anon, authenticated;
grant select on public.profiles, public.households, public.household_members, public.catalog_products,
    public.pantry_batches, public.shopping_items, public.family_history, public.family_invites to authenticated;
grant update(display_name, emoji) on public.profiles to authenticated;
grant update(name) on public.households to authenticated;
grant delete on public.households to authenticated;
grant insert on public.household_members to authenticated;
grant insert, update, delete on public.pantry_batches, public.shopping_items to authenticated;
grant insert on public.family_history to authenticated;
grant update, delete on public.family_history to authenticated;
grant insert, update, delete on public.family_invites to authenticated;
grant update(family_role), delete on public.household_members to authenticated;
grant insert, update, delete on public.catalog_products to authenticated;

create policy profiles_read_family on public.profiles for select to authenticated
using (private.shares_family(id));
create policy profiles_update_self on public.profiles for update to authenticated
using (id = (select auth.uid()) or private.is_admin())
with check (id = (select auth.uid()) or private.is_admin());

create policy households_read_member on public.households for select to authenticated
using (private.is_family_member(id));
create policy households_update_owner on public.households for update to authenticated
using (private.is_family_owner(id)) with check (private.is_family_owner(id));
create policy households_delete_owner on public.households for delete to authenticated
using (private.is_family_owner(id));

create policy members_read_family on public.household_members for select to authenticated
using (private.is_family_member(household_id));
create policy members_update_owner on public.household_members for update to authenticated
using (private.is_family_owner(household_id)) with check (private.is_family_owner(household_id));
create policy members_insert_admin on public.household_members for insert to authenticated
with check (private.is_admin());
create policy members_delete_owner_or_self on public.household_members for delete to authenticated
using (private.is_family_owner(household_id) or user_id = (select auth.uid()));

create policy catalog_read_authenticated on public.catalog_products for select to authenticated using (active);
create policy catalog_admin_all on public.catalog_products for all to authenticated
using (private.is_admin()) with check (private.is_admin());

create policy pantry_read_member on public.pantry_batches for select to authenticated
using (private.is_family_member(household_id));
create policy pantry_insert_adult on public.pantry_batches for insert to authenticated
with check (private.can_edit_family(household_id) and added_by = (select auth.uid()));
create policy pantry_update_adult on public.pantry_batches for update to authenticated
using (private.can_edit_family(household_id)) with check (private.can_edit_family(household_id));
create policy pantry_delete_adult on public.pantry_batches for delete to authenticated
using (private.can_edit_family(household_id));

create policy shopping_read_member on public.shopping_items for select to authenticated
using (private.is_family_member(household_id));
create policy shopping_insert_adult on public.shopping_items for insert to authenticated
with check (private.can_edit_family(household_id) and updated_by = (select auth.uid()));
create policy shopping_update_adult on public.shopping_items for update to authenticated
using (private.can_edit_family(household_id)) with check (private.can_edit_family(household_id));
create policy shopping_delete_adult on public.shopping_items for delete to authenticated
using (private.can_edit_family(household_id));

create policy history_read_member on public.family_history for select to authenticated
using (private.is_family_member(household_id));
create policy history_insert_adult on public.family_history for insert to authenticated
with check (private.can_edit_family(household_id) and actor_id = (select auth.uid()));
create policy history_update_admin on public.family_history for update to authenticated
using (private.is_admin()) with check (private.is_admin());
create policy history_delete_admin on public.family_history for delete to authenticated
using (private.is_admin());

create policy invites_read_owner on public.family_invites for select to authenticated
using (private.is_family_owner(household_id));
create policy invites_insert_owner on public.family_invites for insert to authenticated
with check (private.is_family_owner(household_id) and created_by = (select auth.uid()));
create policy invites_update_owner on public.family_invites for update to authenticated
using (private.is_family_owner(household_id)) with check (private.is_family_owner(household_id));
create policy invites_delete_owner on public.family_invites for delete to authenticated
using (private.is_family_owner(household_id));

create or replace function public.create_household(household_name text)
returns uuid
language plpgsql
security definer
set search_path = ''
as $$
declare new_id uuid;
begin
    if (select auth.uid()) is null then raise exception 'authentication required'; end if;
    insert into public.households(name, owner_id)
    values (trim(household_name), (select auth.uid())) returning id into new_id;
    insert into public.household_members(household_id, user_id, family_role)
    values (new_id, (select auth.uid()), 'owner');
    return new_id;
end;
$$;

create or replace function public.create_family_invite(target_household uuid, lifetime_hours integer default 24)
returns text
language plpgsql
security definer
set search_path = ''
as $$
declare token text;
begin
    if not private.is_family_owner(target_household) then raise exception 'owner access required'; end if;
    token := translate(encode(gen_random_bytes(24), 'base64'), E'+/=\n', '-_');
    delete from public.family_invites where household_id = target_household;
    insert into public.family_invites(household_id, token_hash, expires_at, created_by)
    values (target_household, digest(token, 'sha256'), now() + make_interval(hours => greatest(1, least(lifetime_hours, 72))), (select auth.uid()));
    return token;
end;
$$;

create or replace function public.redeem_family_invite(invite_token text)
returns uuid
language plpgsql
security definer
set search_path = ''
as $$
declare invite_row public.family_invites%rowtype;
begin
    if (select auth.uid()) is null then raise exception 'authentication required'; end if;
    select * into invite_row from public.family_invites
    where token_hash = digest(invite_token, 'sha256') and expires_at > now() and uses_left > 0
    for update skip locked;
    if invite_row.id is null then raise exception 'invalid or expired invite'; end if;
    insert into public.household_members(household_id, user_id, family_role)
    values (invite_row.household_id, (select auth.uid()), 'adult')
    on conflict (household_id, user_id) do nothing;
    delete from public.family_invites where id = invite_row.id;
    return invite_row.household_id;
end;
$$;

revoke all on function public.create_household(text) from public;
revoke all on function public.create_family_invite(uuid, integer) from public;
revoke all on function public.redeem_family_invite(text) from public;
grant execute on function public.create_household(text) to authenticated;
grant execute on function public.create_family_invite(uuid, integer) to authenticated;
grant execute on function public.redeem_family_invite(text) to authenticated;

insert into public.catalog_products(id, name_ru, name_en, category, base_unit, grams_per_piece, density_grams_per_milliliter) values
    (1, 'Молоко 2,5%', 'Milk 2.5%', 'DAIRY', 'MILLILITER', null, 1.03),
    (2, 'Молоко 3,2%', 'Milk 3.2%', 'DAIRY', 'MILLILITER', null, 1.03),
    (3, 'Яйца куриные', 'Chicken eggs', 'EGGS', 'PIECE', 55, null),
    (4, 'Мука пшеничная', 'Wheat flour', 'BAKING', 'GRAM', null, 0.62),
    (5, 'Яблоки', 'Apples', 'FRUIT', 'GRAM', 100, null),
    (6, 'Масло сливочное', 'Butter', 'DAIRY', 'GRAM', null, 0.91),
    (7, 'Сахар', 'Sugar', 'BAKING', 'GRAM', null, 0.85),
    (8, 'Кефир', 'Kefir', 'DAIRY', 'MILLILITER', null, 1.03),
    (9, 'Куриное филе', 'Chicken breast', 'MEAT', 'GRAM', null, null),
    (10, 'Сыр твёрдый', 'Hard cheese', 'DAIRY', 'GRAM', null, null),
    (11, 'Помидоры', 'Tomatoes', 'VEGETABLES', 'GRAM', 120, null),
    (12, 'Картофель', 'Potatoes', 'VEGETABLES', 'GRAM', 150, null),
    (13, 'Лук репчатый', 'Onion', 'VEGETABLES', 'GRAM', 90, null),
    (14, 'Макароны', 'Pasta', 'GRAINS', 'GRAM', null, null),
    (15, 'Масло оливковое', 'Olive oil', 'OTHER', 'MILLILITER', null, 0.91),
    (16, 'Базилик', 'Basil', 'VEGETABLES', 'GRAM', null, null),
    (17, 'Оливки зелёные', 'Green olives', 'OTHER', 'GRAM', null, null),
    (18, 'Тунец', 'Tuna', 'MEAT', 'GRAM', null, null),
    (19, 'Соль', 'Salt', 'OTHER', 'GRAM', null, null),
    (20, 'Перец чёрный', 'Black pepper', 'OTHER', 'GRAM', null, null),
    (1001, 'Творог', 'Cottage cheese', 'DAIRY', 'GRAM', null, null),
    (1002, 'Сметана', 'Sour cream', 'DAIRY', 'GRAM', null, 1.0),
    (1003, 'Сливки', 'Cream', 'DAIRY', 'MILLILITER', null, 1.0),
    (1004, 'Йогурт', 'Yogurt', 'DAIRY', 'GRAM', null, 1.03),
    (1005, 'Моцарелла', 'Mozzarella', 'DAIRY', 'GRAM', null, null),
    (1006, 'Молоко сгущённое', 'Condensed milk', 'DAIRY', 'GRAM', null, 1.3),
    (1007, 'Бананы', 'Bananas', 'FRUIT', 'GRAM', 120, null),
    (1008, 'Лимон', 'Lemon', 'FRUIT', 'GRAM', 100, null),
    (1009, 'Апельсин', 'Orange', 'FRUIT', 'GRAM', 180, null),
    (1010, 'Груши', 'Pears', 'FRUIT', 'GRAM', 150, null),
    (1011, 'Ягоды', 'Berries', 'FRUIT', 'GRAM', null, null),
    (1012, 'Изюм', 'Raisins', 'FRUIT', 'GRAM', null, null),
    (1013, 'Морковь', 'Carrots', 'VEGETABLES', 'GRAM', 90, null),
    (1014, 'Капуста белокочанная', 'White cabbage', 'VEGETABLES', 'GRAM', null, null),
    (1015, 'Чеснок', 'Garlic', 'VEGETABLES', 'GRAM', 5, null),
    (1016, 'Кабачок', 'Zucchini', 'VEGETABLES', 'GRAM', 250, null),
    (1017, 'Огурцы', 'Cucumbers', 'VEGETABLES', 'GRAM', 120, null),
    (1018, 'Перец болгарский', 'Bell pepper', 'VEGETABLES', 'GRAM', 160, null),
    (1019, 'Свёкла', 'Beetroot', 'VEGETABLES', 'GRAM', 180, null),
    (1020, 'Шампиньоны', 'Mushrooms', 'VEGETABLES', 'GRAM', null, null),
    (1021, 'Спаржа', 'Asparagus', 'VEGETABLES', 'GRAM', null, null),
    (1022, 'Горошек зелёный', 'Green peas', 'VEGETABLES', 'GRAM', null, null),
    (1023, 'Кукуруза', 'Corn', 'VEGETABLES', 'GRAM', null, null),
    (1024, 'Шпинат', 'Spinach', 'VEGETABLES', 'GRAM', null, null),
    (1025, 'Укроп', 'Dill', 'VEGETABLES', 'GRAM', null, null),
    (1026, 'Петрушка', 'Parsley', 'VEGETABLES', 'GRAM', null, null),
    (1027, 'Сельдерей', 'Celery', 'VEGETABLES', 'GRAM', null, null),
    (1028, 'Тыква', 'Pumpkin', 'VEGETABLES', 'GRAM', null, null),
    (1029, 'Баклажан', 'Eggplant', 'VEGETABLES', 'GRAM', 250, null),
    (1030, 'Брокколи', 'Broccoli', 'VEGETABLES', 'GRAM', null, null),
    (1031, 'Цветная капуста', 'Cauliflower', 'VEGETABLES', 'GRAM', null, null),
    (1032, 'Говядина', 'Beef', 'MEAT', 'GRAM', null, null),
    (1033, 'Свинина', 'Pork', 'MEAT', 'GRAM', null, null),
    (1034, 'Фарш мясной', 'Minced meat', 'MEAT', 'GRAM', null, null),
    (1035, 'Бекон', 'Bacon', 'MEAT', 'GRAM', null, null),
    (1036, 'Колбаса', 'Sausage', 'MEAT', 'GRAM', null, null),
    (1037, 'Ветчина', 'Ham', 'MEAT', 'GRAM', null, null),
    (1038, 'Индейка', 'Turkey', 'MEAT', 'GRAM', null, null),
    (1039, 'Лосось', 'Salmon', 'MEAT', 'GRAM', null, null),
    (1040, 'Рыба белая', 'White fish', 'MEAT', 'GRAM', null, null),
    (1041, 'Креветки', 'Shrimp', 'MEAT', 'GRAM', null, null),
    (1042, 'Рис', 'Rice', 'GRAINS', 'GRAM', null, null),
    (1043, 'Гречка', 'Buckwheat', 'GRAINS', 'GRAM', null, null),
    (1044, 'Овсяные хлопья', 'Oats', 'GRAINS', 'GRAM', null, null),
    (1045, 'Крупа манная', 'Semolina', 'GRAINS', 'GRAM', null, null),
    (1046, 'Хлеб', 'Bread', 'GRAINS', 'GRAM', 30, null),
    (1047, 'Сухари панировочные', 'Breadcrumbs', 'GRAINS', 'GRAM', null, null),
    (1048, 'Крахмал', 'Starch', 'BAKING', 'GRAM', null, null),
    (1049, 'Разрыхлитель', 'Baking powder', 'BAKING', 'GRAM', null, null),
    (1050, 'Ванильный сахар', 'Vanilla sugar', 'BAKING', 'GRAM', null, null),
    (1051, 'Какао', 'Cocoa', 'BAKING', 'GRAM', null, null),
    (1052, 'Дрожжи', 'Yeast', 'BAKING', 'GRAM', null, null),
    (1053, 'Мёд', 'Honey', 'BAKING', 'GRAM', null, 1.42),
    (1054, 'Соевый соус', 'Soy sauce', 'OTHER', 'MILLILITER', null, 1.16),
    (1055, 'Уксус', 'Vinegar', 'OTHER', 'MILLILITER', null, 1.01),
    (1056, 'Масло подсолнечное', 'Sunflower oil', 'OTHER', 'MILLILITER', null, 0.92),
    (1057, 'Майонез', 'Mayonnaise', 'OTHER', 'GRAM', null, 0.94),
    (1058, 'Горчица', 'Mustard', 'OTHER', 'GRAM', null, 1.05),
    (1059, 'Орехи', 'Nuts', 'OTHER', 'GRAM', null, null),
    (1060, 'Шоколад', 'Chocolate', 'OTHER', 'GRAM', null, null)
on conflict (id) do update set
    name_ru = excluded.name_ru,
    name_en = excluded.name_en,
    category = excluded.category,
    base_unit = excluded.base_unit,
    grams_per_piece = excluded.grams_per_piece,
    density_grams_per_milliliter = excluded.density_grams_per_milliliter,
    updated_at = now();

alter publication supabase_realtime add table public.household_members;
alter publication supabase_realtime add table public.pantry_batches;
alter publication supabase_realtime add table public.shopping_items;
alter publication supabase_realtime add table public.family_history;
