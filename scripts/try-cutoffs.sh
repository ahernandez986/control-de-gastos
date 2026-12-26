#!/usr/bin/env bash
# Adds an invented account with closed periods to the newest demo user of the local database, to try the
# cutoffs without waiting for a period to close. It only reaches the container of docker compose.
# First start the demo in the app, then run this and open Movimientos again.
set -euo pipefail

db=$(docker ps -q --filter label=com.docker.compose.project=control-de-gastos --filter label=com.docker.compose.service=db)
if [[ -z $db ]]; then
  echo "The local database is not running: docker compose up -d" >&2
  exit 1
fi

docker exec -i "$db" psql -U gastos -d gastos -v ON_ERROR_STOP=1 --quiet --tuples-only --no-align <<'SQL'
BEGIN;
-- The last cutoff was on the last weekday that is at least 5 days ago.
CREATE TEMP TABLE sample ON COMMIT DROP AS
SELECT gen_random_uuid() AS account_id, gen_random_uuid() AS card_id, u.id AS user_id, d.day::date AS cutoff
FROM (SELECT id FROM users WHERE is_demo ORDER BY created_at DESC LIMIT 1) u,
     (SELECT max(day) AS day
      FROM generate_series((now() AT TIME ZONE 'America/Mexico_City')::date - 11,
                           (now() AT TIME ZONE 'America/Mexico_City')::date - 5, interval '1 day') day
      WHERE extract(isodow FROM day) < 6) d
WHERE NOT EXISTS (SELECT FROM credit_accounts a WHERE a.user_id = u.id AND a.alias = 'Prueba de cortes');

INSERT INTO credit_accounts (id, user_id, request_id, bank, alias, starts_on, created_at)
SELECT account_id, user_id, gen_random_uuid(), 'BANAMEX', 'Prueba de cortes', cutoff - 75, now() FROM sample;

INSERT INTO cutoff_rules (id, user_id, account_id, from_period, first_month, cutoff_day, cutoff_type, payment_days)
SELECT gen_random_uuid(), user_id, account_id, 1, date_trunc('month', cutoff) - interval '2 months',
       extract(day FROM cutoff), 'PREVIOUS_BUSINESS_DAY', 20
FROM sample;

INSERT INTO cards (id, user_id, account_id, ending, type, created_at)
SELECT card_id, user_id, account_id, '111', 'PHYSICAL', now() FROM sample;

INSERT INTO transactions (id, user_id, request_id, account_id, card_id, amount, merchant, date, category, created_at)
SELECT gen_random_uuid(), user_id, gen_random_uuid(), account_id, card_id, p.amount, p.merchant, cutoff + p.days,
       p.category, now()
FROM sample,
     (VALUES (-40, 520.00, 'Tienda Azul', 'HOME'), (-15, 350.00, 'Supermercado Luna', 'GROCERIES'),
             (-1, 85.50, 'Café Ejemplo', 'RESTAURANTS'), (0, 240.00, 'Librería Centro', 'EDUCATION'),
             (1, 99.75, 'Farmacia Luna', 'HEALTH')) AS p (days, amount, merchant, category);

SELECT coalesce((SELECT 'Added "Prueba de cortes". Its last cutoff is estimated around ' || cutoff FROM sample),
                'Nothing added: start the demo in the app first, or that account already exists');
COMMIT;
SQL
