-- Sletter et tombstone-record som feiler.
-- Siden det er en tiltaksdeltakelse koblet til nevnte gjennomføring så kan ikke tombstone prosesseres.
-- Det neste recorded i køen (id 99555) er en upsert på samme gjennomføring (med nytt orgnummer fra Arena),
-- og tombstonen ville derfor i praksis vært en noop.
delete
from kafka_consumer_record
where id = 99554
  and retries >= 24;
