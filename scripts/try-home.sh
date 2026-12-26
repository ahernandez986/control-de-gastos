#!/usr/bin/env bash
# Adds three invented accounts to the newest demo user of the local database, to see every alert of Inicio
# on any day. It only reaches the container of docker compose.
# First start the demo in the app, then run this and open Inicio again.
set -euo pipefail

db=$(docker ps -q --filter label=com.docker.compose.project=control-de-gastos --filter label=com.docker.compose.service=db)
if [[ -z $db ]]; then
  echo "The local database is not running: docker compose up -d" >&2
  exit 1
fi

docker exec -i "$db" psql -U gastos -d gastos -v ON_ERROR_STOP=1 --quiet --tuples-only --no-align <<'SQL'
BEGIN;
CREATE TEMP TABLE today ON COMMIT DROP AS
SELECT (now() AT TIME ZONE 'America/Mexico_City')::date AS day;

-- The open period of the first account ends on the next weekday, today included. The last one of the others
-- ended on a weekday about 10 days ago, and is paid on the next weekday after today. A bank holiday can move these dates.
CREATE TEMP TABLE sample ON COMMIT DROP AS
SELECT gen_random_uuid() AS account_id, gen_random_uuid() AS card_id, gen_random_uuid() AS other_card_id,
       u.id AS user_id, a.alias, a.spending_limit, a.cutoff,
       CASE WHEN a.cutoff < t.day THEN c.payment - a.cutoff ELSE 20 END AS payment_days
FROM (SELECT id FROM users WHERE is_demo ORDER BY created_at DESC LIMIT 1) u, today t,
     LATERAL (SELECT (SELECT min(d)::date FROM generate_series(t.day, t.day + 3, interval '1 day') d
                      WHERE extract(isodow FROM d) < 6) AS coming,
                     (SELECT max(d)::date FROM generate_series(t.day - 13, t.day - 10, interval '1 day') d
                      WHERE extract(isodow FROM d) < 6) AS closed,
                     (SELECT min(d)::date FROM generate_series(t.day + 1, t.day + 3, interval '1 day') d
                      WHERE extract(isodow FROM d) < 6) AS payment) c,
     LATERAL (VALUES ('Cerca del corte', 1000.00, c.coming), ('Por pagar', 500.00, c.closed),
                     ('Sin avisos', NULL, c.closed)) AS a (alias, spending_limit, cutoff)
WHERE NOT EXISTS (SELECT FROM credit_accounts e WHERE e.user_id = u.id AND e.alias = 'Cerca del corte');
UPDATE sample SET payment_days = 20 WHERE alias = 'Sin avisos';

INSERT INTO credit_accounts (id, user_id, request_id, bank, alias, spending_limit, starts_on, created_at)
SELECT account_id, user_id, gen_random_uuid(), 'BANAMEX', alias, spending_limit, cutoff - 45, now() FROM sample;

INSERT INTO cutoff_rules (id, user_id, account_id, from_period, first_month, cutoff_day, cutoff_type, payment_days)
SELECT gen_random_uuid(), user_id, account_id, 1, date_trunc('month', cutoff) - interval '1 month',
       extract(day FROM cutoff), 'PREVIOUS_BUSINESS_DAY', payment_days
FROM sample;

INSERT INTO cards (id, user_id, account_id, ending, type, created_at)
SELECT card_id, user_id, account_id, '111', 'PHYSICAL', now() FROM sample
UNION ALL
SELECT other_card_id, user_id, account_id, '222', 'VIRTUAL', now() FROM sample;

-- 850 of 1,000 near the cutoff; 501.50 of 500 with 320 to pay; and 240 without a limit.
INSERT INTO transactions (id, user_id, request_id, account_id, card_id, amount, merchant, date, category, created_at)
SELECT gen_random_uuid(), s.user_id, gen_random_uuid(), s.account_id,
       CASE WHEN p.other THEN s.other_card_id ELSE s.card_id END, p.amount, p.merchant, t.day - p.days_ago,
       p.category, now()
FROM sample s, today t,
     (VALUES ('Cerca del corte', false, 480.00, 'Supermercado Luna', 6, 'GROCERIES'),
             ('Cerca del corte', true, 220.00, 'Café Ejemplo', 0, 'RESTAURANTS'),
             ('Cerca del corte', false, 150.00, 'Farmacia Sol', 0, 'HEALTH'),
             ('Por pagar', false, 320.00, 'Tienda Azul', 20, 'HOME'),
             ('Por pagar', false, 400.00, 'Supermercado Luna', 3, 'GROCERIES'),
             ('Por pagar', true, 101.50, 'Librería Centro', 1, NULL),
             ('Sin avisos', false, 240.00, 'Café Ejemplo', 2, 'RESTAURANTS'))
       AS p (alias, other, amount, merchant, days_ago, category)
WHERE p.alias = s.alias;

SELECT coalesce((SELECT 'Added ' || string_agg('"' || alias || '"', ', ') FROM sample),
                'Nothing added: start the demo in the app first, or those accounts already exist');
COMMIT;
SQL
