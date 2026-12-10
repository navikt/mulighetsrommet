CREATE TEMP TABLE v574_fylke_map (
    navn text PRIMARY KEY,
    kostnadssted text NOT NULL
) ON COMMIT DROP;

INSERT INTO v574_fylke_map (navn, kostnadssted)
VALUES
    ('nav øst-viken', '0287'),
    ('nav vestland', '1202'),
    ('nav innlandet', '0587'),
    ('nav agder', '1000'),
    ('nav oslo', '0387'),
    ('nav rogaland', '1187'),
    ('nav trøndelag', '5700'),
    ('nav troms og finnmark', '1987'),
    ('nav vestfold og telemark', '0800'),
    ('nav vest-viken', '0600'),
    ('nav nordland', '1800');

CREATE TEMP TABLE v574_candidates ON COMMIT DROP AS
SELECT DISTINCT
    g.id,
    g.ansvarlig_enhet AS gammel_verdi,
    CASE
        WHEN egen.type = 'FYLKE' THEN COALESCE(egen_map.kostnadssted, '0387')
        WHEN forelder.type = 'FYLKE' THEN COALESCE(forelder_map.kostnadssted, '0387')
        ELSE '0387'
    END AS nytt_kostnadssted
FROM gjennomforing g
LEFT JOIN nav_enhet egen ON egen.enhetsnummer = g.ansvarlig_enhet
LEFT JOIN v574_fylke_map egen_map ON egen_map.navn = lower(trim(egen.navn))
LEFT JOIN nav_enhet forelder ON forelder.enhetsnummer = egen.overordnet_enhet
LEFT JOIN v574_fylke_map forelder_map ON forelder_map.navn = lower(trim(forelder.navn))
WHERE g.ansvarlig_enhet IS NOT NULL
  AND NOT EXISTS (
      SELECT 1
      FROM kostnadssted k
      WHERE k.enhetsnummer = g.ansvarlig_enhet
  );

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM v574_candidates) THEN
        IF EXISTS (
            SELECT 1
            FROM v574_fylke_map m
            WHERE (
                SELECT count(*)
                FROM nav_enhet n
                WHERE lower(trim(n.navn)) = m.navn
                  AND n.type = 'FYLKE'
            ) <> 1
        ) THEN
            RAISE EXCEPTION 'V574 krever nøyaktig én nav_enhet av type FYLKE for hvert fylkesnavn';
        END IF;

        IF EXISTS (
            SELECT 1
            FROM v574_fylke_map m
            WHERE NOT EXISTS (
                SELECT 1 FROM kostnadssted k WHERE k.enhetsnummer = m.kostnadssted
            )
               OR NOT EXISTS (
                SELECT 1 FROM nav_enhet n WHERE n.enhetsnummer = m.kostnadssted
            )
        ) THEN
            RAISE EXCEPTION 'V574 mangler et mål i kostnadssted eller nav_enhet';
        END IF;

        UPDATE gjennomforing g
        SET ansvarlig_enhet = c.nytt_kostnadssted
        FROM v574_candidates c
        WHERE g.id = c.id
          AND g.ansvarlig_enhet = c.gammel_verdi;
    END IF;

    IF EXISTS (
        SELECT 1
        FROM gjennomforing g
        WHERE g.ansvarlig_enhet IS NOT NULL
          AND NOT EXISTS (
              SELECT 1 FROM kostnadssted k WHERE k.enhetsnummer = g.ansvarlig_enhet
          )
    ) THEN
        RAISE EXCEPTION 'V574 etterlot en ansvarlig_enhet uten gyldig kostnadssted';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM v574_candidates c
        WHERE NOT EXISTS (
            SELECT 1 FROM nav_enhet n WHERE n.enhetsnummer = c.nytt_kostnadssted
        )
    ) THEN
        RAISE EXCEPTION 'V574 etterlot en endret ansvarlig_enhet uten nav_enhet';
    END IF;
END $$;
