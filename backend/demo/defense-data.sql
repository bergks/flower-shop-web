BEGIN;
SELECT pg_advisory_xact_lock(52001, 120100);

-- Customer 1 marks a completed batch. The customer is referenced by seeded orders.
SELECT EXISTS (SELECT 1 FROM customers WHERE id = 'de120001-0000-4000-8000-000000000001') AS demo_exists \gset
\if :demo_exists
    COMMIT;
    \echo DEMO_ALREADY_EXISTS
    \quit
\endif

INSERT INTO customers (id, full_name, phone, email, active)
SELECT ('de120001-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid, full_name,
       '+7 (000) 120-00-' || lpad(n::text, 2, '0'), 'demo.' || login || '@example.com', n <= 22
FROM (VALUES
    (1, 'Алина Морозова', 'alina.morozova'), (2, 'Михаил Данилов', 'mikhail.danilov'),
    (3, 'Виктория Миронова', 'viktoria.mironova'), (4, 'Артём Белозёров', 'artem.belozerov'),
    (5, 'Полина Крылова', 'polina.krylova'), (6, 'Тимур Орлов', 'timur.orlov'),
    (7, 'Софья Лебедева', 'sofia.lebedeva'), (8, 'Кирилл Астахов', 'kirill.astakhov'),
    (9, 'Дарья Власова', 'daria.vlasova'), (10, 'Алексей Блинов', 'aleksey.blinov'),
    (11, 'Елизавета Макарова', 'elizaveta.makarova'), (12, 'Илья Савельев', 'ilya.saveliev'),
    (13, 'Надежда Громова', 'nadezhda.gromova'), (14, 'Вадим Осипов', 'vadim.osipov'),
    (15, 'Вероника Зимина', 'veronika.zimina'), (16, 'Роман Котов', 'roman.kotov'),
    (17, 'Таисия Жукова', 'taisia.zhukova'), (18, 'Павел Тихонов', 'pavel.tikhonov'),
    (19, 'Юлия Колесникова', 'yulia.kolesnikova'), (20, 'Глеб Родин', 'gleb.rodin'),
    (21, 'Ксения Баженова', 'ksenia.bazhenova'), (22, 'Степан Медведев', 'stepan.medvedev'),
    (23, 'Лидия Фомина', 'lidia.fomina'), (24, 'Денис Климов', 'denis.klimov'),
    (25, 'Ирина Белова', 'irina.belova')
) AS data(n, full_name, login);

INSERT INTO bouquets (id, name, description, price, active)
SELECT ('de120002-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid, name, description, price, n <= 13
FROM (VALUES
    (1, 'Розовое облако', 'Розовые кустовые розы и эустомы в матовой кремовой упаковке.', 3000.00),
    (2, 'Утро в Провансе', 'Лавандовый статице, ромашковая хризантема и веточки эвкалипта.', 2190.00),
    (3, 'Пионовая нежность', 'Пионовидные розы, белая фрезия и мягкая сатиновая лента.', 5000.00),
    (4, 'Белая классика', 'Белые розы и гипсофила, собранные в строгую круглую композицию.', 3650.00),
    (5, 'Французский сад', 'Садовые розы, ранункулюсы и зелень в воздушной композиции.', 5890.00),
    (6, 'Красный бархат', 'Бордовые розы и гиперикум в лаконичной тёмной упаковке.', 4550.00),
    (7, 'Лавандовый сон', 'Сиреневая эустома, статице и эвкалипт с тонким ароматом.', 2790.00),
    (8, 'Цитрусовый полдень', 'Жёлтые герберы, оранжевые розы и зелёные акценты.', 2470.00),
    (9, 'Песочная открытка', 'Мини-букет из альстромерии и бежевых гвоздик для небольшого подарка.', 1490.00),
    (10, 'Персиковый свет', 'Персиковые розы и кремовые диантусы в упаковке из кальки.', 3190.00),
    (11, 'Северное сияние', 'Лиловые розы, белые эустомы и серебристые листья эвкалипта.', 6790.00),
    (12, 'Берёзовая роща', 'Белые хризантемы, матрикария и салал в светлом крафте.', 1890.00),
    (13, 'Малиновый закат', 'Малиновые розы и кремовые альстромерии, перевязанные лентой.', 3980.00),
    (14, 'Сентябрьский этюд', 'Сезонная композиция из георгин и декоративной капусты.', 2690.00),
    (15, 'Имбирные сумерки', 'Сезонные янтарные хризантемы, краспедия и сухоцветы.', 3490.00)
) AS data(n, name, description, price);

WITH staff (id, email, full_name, password_hash, role_name) AS (VALUES
    ('de120004-0000-4000-8000-000000000001'::uuid, 'demo.manager1@example.com', 'Марина Волкова', :'manager1_hash', 'MANAGER'),
    ('de120004-0000-4000-8000-000000000002'::uuid, 'demo.manager2@example.com', 'Олег Васильев', :'manager2_hash', 'MANAGER'),
    ('de120004-0000-4000-8000-000000000003'::uuid, 'demo.viewer1@example.com', 'Анастасия Федотова', :'viewer1_hash', 'VIEWER'),
    ('de120004-0000-4000-8000-000000000004'::uuid, 'demo.viewer2@example.com', 'Никита Рябов', :'viewer2_hash', 'VIEWER')
), inserted AS (
    INSERT INTO user_accounts (id, email, full_name, password_hash, must_change_password, created_at, updated_at)
    SELECT id, email, full_name, password_hash, true, now() - interval '100 days', now() FROM staff
    RETURNING id
)
INSERT INTO user_roles (user_id, role_id)
SELECT inserted.id, (SELECT id FROM roles WHERE name = staff.role_name) FROM inserted JOIN staff USING (id);

-- Keep open orders recent, and distribute the completed orders across the full period.
WITH periods (status, count, offset_id, min_age, max_age) AS (VALUES
    ('NEW', 20, 0, 0, 12), ('CONFIRMED', 15, 20, 1, 21), ('IN_DELIVERY', 10, 35, 1, 10),
    ('DELIVERED', 45, 45, 4, current_date - (current_date - interval '3 months')::date),
    ('CANCELLED', 10, 90, 8, current_date - (current_date - interval '3 months')::date - 4)
), planned AS (
    SELECT n + offset_id AS id, status, n,
           current_date - (min_age + (n - 1) * (max_age - min_age) / (count - 1)) AS order_date,
           CASE WHEN status = 'DELIVERED' AND n >= 34 THEN 23 + n % 3 ELSE 1 + (n * 7 + offset_id) % 22 END AS customer_n,
           CASE WHEN status = 'DELIVERED' AND n >= 34 THEN 14 + n % 2
                WHEN (n + offset_id) % 9 < 3 THEN 1 + (n + offset_id) % 9
                ELSE 4 + (n * 3 + offset_id) % 10 END AS bouquet_n,
           CASE WHEN (n + offset_id) % 13 = 0 THEN 4 WHEN (n + offset_id) % 5 = 0 THEN 2 ELSE 1 END AS quantity,
           (status = 'DELIVERED' AND n >= 34) OR (status = 'CANCELLED' AND n >= 8) AS archived
    FROM periods CROSS JOIN LATERAL generate_series(1, count) AS n
), numbered AS (
    SELECT planned.*, nextval('order_number_seq')::text AS number
    FROM planned ORDER BY id
)
INSERT INTO orders (id, order_number, customer_id, bouquet_id, quantity, total_price, status,
                    order_date, delivery_date, description, paid, archived, created_at, updated_at)
SELECT ('de120003-0000-4000-8000-' || lpad(numbered.id::text, 12, '0'))::uuid,
       'ORD-' || lpad(number, greatest(6, length(number)), '0'),
       ('de120001-0000-4000-8000-' || lpad(customer_n::text, 12, '0'))::uuid,
       b.id, quantity, quantity * b.price, status, order_date,
       CASE status WHEN 'NEW' THEN CASE WHEN n % 2 = 0 THEN current_date + (n % 4) END
            WHEN 'CONFIRMED' THEN current_date + (n % 4)
            WHEN 'IN_DELIVERY' THEN current_date WHEN 'DELIVERED' THEN order_date + (n % 3) END,
       (ARRAY[NULL, 'Добавить открытку без подписи.', 'Позвонить получателю за 30 минут.', NULL,
              'Подарок к годовщине, упаковка в светлых тонах.', 'Передать администратору на стойке.',
              NULL, 'Без сильно пахнущих цветов.'])[1 + numbered.id % 8],
       CASE status WHEN 'DELIVERED' THEN n % 7 <> 0 WHEN 'CANCELLED' THEN false ELSE n % 3 = 0 END,
       archived, least(now(), order_date + time '09:00'),
       least(now(), order_date + CASE WHEN status = 'DELIVERED' THEN n % 3 ELSE 0 END + time '16:00')
FROM numbered JOIN bouquets b ON b.id = ('de120002-0000-4000-8000-' || lpad(bouquet_n::text, 12, '0'))::uuid;

WITH tags AS (
    SELECT ARRAY['Срочный', 'VIP', 'Самовывоз', 'День рождения', 'Свадьба', 'Сюрприз',
                 'Корпоративный', 'Повторный клиент', 'Открытка', 'Анонимный'] AS names
)
INSERT INTO order_tags (order_id, tag)
SELECT ('de120003-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid, names[1 + (n + step) % 10]
FROM tags CROSS JOIN generate_series(1, 100) AS n
CROSS JOIN LATERAL generate_series(0, CASE WHEN n % 7 = 0 THEN 2 ELSE 0 END) AS step
WHERE n % 4 <> 0;

INSERT INTO order_notes (id, order_id, author_id, content, pinned, created_at, updated_at)
SELECT ('de120005-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid, o.id,
       ('de120004-0000-4000-8000-' || lpad((1 + n % 2)::text, 12, '0'))::uuid,
       (ARRAY['Клиент подтвердил состав букета в переписке.', 'Согласована матовая упаковка и лента без логотипа.',
              'Уточнили время вручения. Учесть при передаче смены.', 'Текст для открытки подтверждён клиентом.',
              'Замену оттенка согласовали. Размер композиции прежний.', 'Проверили телефон получателя перед сборкой.',
              'Подготовили фото композиции для согласования.', 'Попросили приложить памятку по уходу за цветами.',
              'Заказ передан напарнику с подтверждёнными пожеланиями.', 'Клиент предпочитает нейтральные пастельные оттенки.'])[1 + (n - 1) % 10],
       n % 5 = 0, least(now(), o.created_at + n * interval '5 minutes'),
       least(now(), o.created_at + n * interval '5 minutes')
FROM generate_series(1, 40) AS n
JOIN orders o ON o.id = ('de120003-0000-4000-8000-' || lpad((1 + (n - 1) % 24 * 4)::text, 12, '0'))::uuid;

COMMIT;
\echo DEMO_CREATED
