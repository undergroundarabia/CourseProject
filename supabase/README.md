# Supabase для ХолодОС

Облачный слой выключен пока в локальных настройках нет адреса проекта и publishable key. Локальная Room-демонстрация при этом продолжает работать без изменений.

## Развёртывание

1. Создать бесплатный проект Supabase.
2. Применить `migrations/202611170001_initial_family_sync.sql` через SQL Editor или `supabase db push`.
3. Создать учебных пользователей в разделе Authentication. В user metadata можно указать `display_name` и `emoji`.
4. Для учебного администратора один раз выполнить в SQL Editor:

```sql
update public.profiles
set app_role = 'admin'
where id = '<uuid учебного администратора>';
```

5. Добавить в локальный `local.properties`, который уже исключён из Git:

```properties
HOLODOS_SUPABASE_URL=https://PROJECT_REF.supabase.co
HOLODOS_SUPABASE_PUBLISHABLE_KEY=sb_publishable_...
```

6. Пересобрать приложение. Значения попадут в `BuildConfig`, а `SupabaseConfig.isConfigured` включит облачный шлюз.

В APK разрешено помещать только publishable key. Secret key и старый `service_role` ключ нельзя добавлять в приложение или Git.

## Проверка политик

При установленном Supabase CLI и Docker:

```bash
supabase start
supabase db reset
supabase test db
```

`tests/rls_contract.sql` проверяет наличие таблиц, включённый RLS, отсутствие доступа у `anon` к семейным данным и необходимые права для авторизованного клиента.

## Модель доступа

- `guest` не авторизован в Supabase и не получает семейные строки;
- `child` читает семейные данные, но не изменяет холодильник и покупки;
- `adult` читает и изменяет холодильник, покупки и историю своей семьи;
- `owner` дополнительно управляет семьёй, ролями и приглашениями;
- `admin` проходит серверные проверки для всех семей, но его роль назначается только доверенным SQL или серверным процессом.

Приглашение создаётся PostgreSQL функцией из 24 случайных байтов. В таблице хранится только SHA-256 хэш, срок действия ограничен 24 часами, после использования строка удаляется.
