begin;
create extension if not exists pgtap with schema extensions;

select plan(22);

select has_table('public', 'profiles');
select has_table('public', 'households');
select has_table('public', 'household_members');
select has_table('public', 'catalog_products');
select has_table('public', 'pantry_batches');
select has_table('public', 'shopping_items');
select has_table('public', 'family_history');
select has_table('public', 'family_invites');

select ok((select relrowsecurity from pg_class where oid = 'public.profiles'::regclass), 'profiles uses RLS');
select ok((select relrowsecurity from pg_class where oid = 'public.households'::regclass), 'households uses RLS');
select ok((select relrowsecurity from pg_class where oid = 'public.household_members'::regclass), 'members use RLS');
select ok((select relrowsecurity from pg_class where oid = 'public.catalog_products'::regclass), 'catalog uses RLS');
select ok((select relrowsecurity from pg_class where oid = 'public.pantry_batches'::regclass), 'pantry uses RLS');
select ok((select relrowsecurity from pg_class where oid = 'public.shopping_items'::regclass), 'shopping uses RLS');
select ok((select relrowsecurity from pg_class where oid = 'public.family_history'::regclass), 'history uses RLS');
select ok((select relrowsecurity from pg_class where oid = 'public.family_invites'::regclass), 'invites use RLS');

select ok(not has_table_privilege('anon', 'public.pantry_batches', 'select'), 'anon cannot read pantry');
select ok(not has_table_privilege('anon', 'public.shopping_items', 'select'), 'anon cannot read shopping');
select ok(has_table_privilege('authenticated', 'public.pantry_batches', 'select'), 'authenticated may query pantry through RLS');
select ok(has_table_privilege('authenticated', 'public.pantry_batches', 'insert'), 'authenticated adults may insert through RLS');

select has_function('public', 'create_family_invite', array['uuid', 'integer']);
select has_function('public', 'redeem_family_invite', array['text']);

select * from finish();
rollback;
