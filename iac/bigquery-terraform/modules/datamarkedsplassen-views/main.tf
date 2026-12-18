module "mr_api_tiltakstype_view" {
  view_id             = "tiltakstype_view"
  source              = "../google-bigquery-view"
  deletion_protection = false
  dataset_id          = var.mr_api_datastream_dataset_id
  view_schema = jsonencode(
    [
      {
        mode        = "NULLABLE"
        name        = "id"
        type        = "STRING"
        description = "Unik ID for tiltakstypen."
      },
      {
        mode        = "NULLABLE"
        name        = "navn"
        type        = "STRING"
        description = "Navn til tiltakstypen."
      },
      {
        mode        = "NULLABLE"
        name        = "tiltakskode"
        type        = "STRING"
        description = "Tiltakskode hos Valp."
      },
      {
        mode        = "NULLABLE"
        name        = "arena_tiltakskode"
        type        = "STRING"
        description = "Tiltakskode fra Arena."
      },
    ]
  )
  view_query = <<EOF
SELECT
  id,
  navn,
  tiltakskode,
  arena_kode as arena_tiltakskode
FROM `${var.gcp_project["project"]}.${var.mr_api_datastream_dataset_id}.public_tiltakstype`
WHERE tiltakskode IS NOT NULL
EOF
}

module "mr_api_avtale_view" {
  view_id             = "avtale_view"
  source              = "../google-bigquery-view"
  deletion_protection = false
  dataset_id          = var.mr_api_datastream_dataset_id
  view_schema = jsonencode(
    [
      {
        mode        = "NULLABLE"
        name        = "id"
        type        = "STRING"
        description = "ID til avtalen."
      },
      {
        mode        = "NULLABLE"
        name        = "tiltakstype_id"
        type        = "STRING"
        description = "ID til tiltakstypen."
      },
      {
        mode        = "NULLABLE"
        name        = "sakarkiv_nummer"
        type        = "STRING"
        description = "Saksnummer til avtalens sak i sakarkivet (Public 360)."
      },
      {
        mode        = "NULLABLE"
        name        = "start_dato"
        type        = "DATE"
        description = "Start-datoen til avtalen."
      },
      {
        mode        = "NULLABLE"
        name        = "slutt_dato"
        type        = "DATE"
        description = "Slutt-datoen til avtalen. Denne kan være åpen (null), ellers indikerer den siste dagen som avtalen er pågående."
      },
      {
        mode        = "NULLABLE"
        name        = "status"
        type        = "STRING"
        description = "Status til avtalen. Dette kan være en av følgende verdier: 'UTKAST', 'AKTIV', 'AVBRUTT', 'AVSLUTTET'."
      },
      {
        mode        = "NULLABLE"
        name        = "avtaletype"
        type        = "STRING"
        description = <<EOF
Indikerer hvilken type avtale som har blitt inngått.

RAMMEAVTALE: Offentlig anskaffet rammeavtale.
FORHANDSGODKJENT: Avtaler med forhåndsgodkjente tiltaksleverandører.
OFFENTLIG_OFFENTLIG: Om dette er en avtale med offentlig-offentlig samarbeid.
AVTALE: Enkelte avtaler som ikke faller under resten av kategoriene.
EOF
      },
      {
        mode        = "NULLABLE"
        name        = "opprettet_tidspunkt"
        type        = "TIMESTAMP"
        description = "Tidspunktet som avtalen ble opprettet (i databasen). Merk at dette tidspunktet ofte ikke samsvarer med når avtalen initielt ble opprettet (gjelder bl.a. for alle avtaler som har blitt overført fra Arena)."
      },
      {
        mode        = "NULLABLE"
        name        = "oppdatert_tidspunkt"
        type        = "TIMESTAMP"
        description = "Tidspunktet som avtalen sist ble oppdatert (i databasen)."
      },
      {
        mode        = "NULLABLE"
        name        = "avbrutt_tidspunkt"
        type        = "TIMESTAMP"
        description = "Indikerer om avtalen har blitt avbrutt eller ikke."
      },
    ]
  )
  view_query = <<EOF
SELECT
  id,
  tiltakstype_id,
  sakarkiv_nummer,
  start_dato,
  slutt_dato,
  status,
  avtaletype,
  created_at as opprettet_tidspunkt,
  updated_at as oppdatert_tidspunkt,
  avbrutt_tidspunkt
FROM `${var.gcp_project["project"]}.${var.mr_api_datastream_dataset_id}.public_avtale`
EOF
}

module "mr_api_gjennomforing_view" {
  view_id             = "gjennomforing_view"
  source              = "../google-bigquery-view"
  deletion_protection = false
  dataset_id          = var.mr_api_datastream_dataset_id
  view_schema = jsonencode(
    [
      {
        mode        = "NULLABLE"
        name        = "id"
        type        = "STRING"
        description = "ID til gjennomføringen."
      },
      {
        mode        = "NULLABLE"
        name        = "tiltakstype_id"
        type        = "STRING"
        description = "ID til tiltakstypen."
      },
      {
        mode        = "NULLABLE"
        name        = "avtale_id"
        type        = "STRING"
        description = "ID til avtalen."
      },
      {
        mode        = "NULLABLE"
        name        = "tiltaksnummer"
        type        = "STRING"
        description = "Tiltaksnummer fra saken i Arena. Format: `<år>#<løpenummer>`."
      },
      {
        mode        = "NULLABLE"
        name        = "start_dato"
        type        = "DATE"
        description = "Start-datoen til gjennomføringen."
      },
      {
        mode        = "NULLABLE"
        name        = "slutt_dato"
        type        = "DATE"
        description = "Slutt-datoen til gjennomføringen. Denne kan være åpen (null), ellers indikerer den siste dagen som gjennomføringen er pågående."
      },
      {
        mode        = "NULLABLE"
        name        = "status"
        type        = "STRING"
        description = "Status til gjennomføringen. Dette kan være en av følgende verdier: 'GJENNOMFORES', 'AVLYST', 'AVBRUTT', 'AVSLUTTET'."
      },
      {
        mode        = "NULLABLE"
        name        = "opprettet_tidspunkt"
        type        = "TIMESTAMP"
        description = "Tidspunktet som gjennomføringen ble opprettet (i databasen). Merk at dette tidspunktet ofte ikke samsvarer med når gjennomføringen initielt ble opprettet (gjelder bl.a. for alle gjennomføringer som har blitt overført fra Arena)."
      },
      {
        mode        = "NULLABLE"
        name        = "oppdatert_tidspunkt"
        type        = "TIMESTAMP"
        description = "Tidspunktet som gjennomføringen sist ble oppdatert (i databasen)."
      },
    ]
  )
  view_query = <<EOF
SELECT
  id,
  tiltakstype_id,
  avtale_id,
  arena_tiltaksnummer as tiltaksnummer,
  start_dato,
  slutt_dato,
  status,
  created_at as opprettet_tidspunkt,
  updated_at as oppdatert_tidspunkt
FROM `${var.gcp_project["project"]}.${var.mr_api_datastream_dataset_id}.public_gjennomforing`
EOF
}

module "mr_api_gjennomforing_nav_enhet_view" {
  view_id             = "gjennomforing_nav_enhet_view"
  source              = "../google-bigquery-view"
  deletion_protection = false
  dataset_id          = var.mr_api_datastream_dataset_id
  view_schema = jsonencode(
    [
      {
        mode        = "NULLABLE"
        name        = "gjennomforing_id"
        type        = "STRING"
        description = "ID til gjennomføringen."
      },
      {
        mode        = "NULLABLE"
        name        = "enhetsnummer"
        type        = "STRING"
        description = "Enhetsnummeret til gjennomføringen."
      },
    ]
  )
  view_query = <<EOF
SELECT
  gjennomforing_id,
  enhetsnummer,
FROM `${var.gcp_project["project"]}.${var.mr_api_datastream_dataset_id}.public_gjennomforing_nav_enhet`
EOF
}

module "mr_api_avtale_nav_enhet_view" {
  view_id             = "avtale_nav_enhet_view"
  source              = "../google-bigquery-view"
  deletion_protection = false
  dataset_id          = var.mr_api_datastream_dataset_id
  view_schema = jsonencode(
    [
      {
        mode        = "NULLABLE"
        name        = "avtale_id"
        type        = "STRING"
        description = "ID til avtalen."
      },
      {
        mode        = "NULLABLE"
        name        = "enhetsnummer"
        type        = "STRING"
        description = "Enhetsnummeret til avtalen."
      },
    ]
  )
  view_query = <<EOF
SELECT
  avtale_id,
  enhetsnummer,
FROM `${var.gcp_project["project"]}.${var.mr_api_datastream_dataset_id}.public_avtale_nav_enhet`
EOF
}

module "mr_api_del_med_bruker_view" {
  view_id             = "del_med_bruker_view"
  source              = "../google-bigquery-view"
  deletion_protection = false
  dataset_id          = var.mr_api_datastream_dataset_id
  view_schema = jsonencode(
    [
      {
        mode        = "NULLABLE"
        name        = "id"
        type        = "INTEGER"
        description = "ID til Del med bruker-raden."
      },
      {
        mode        = "NULLABLE"
        name        = "tiltakskode"
        type        = "STRING"
        description = "Tiltakskode til tiltaket som er delt med bruker"
      },
      {
        mode        = "NULLABLE"
        name        = "tiltakstype_navn"
        type        = "STRING"
        description = "Navn på tiltakstypen til tiltaket som er delt med bruker"
      },
      {
        mode        = "NULLABLE"
        name        = "delt_fra_fylke"
        type        = "STRING"
        description = "Enhetsnummer for fylket til veileder som har delt med bruker"
      },
      {
        mode        = "NULLABLE"
        name        = "delt_fra_enhet"
        type        = "STRING"
        description = "Enhetsnummet for nav-kontoret til veileder som har delt med bruker"
      },
      {
        mode        = "NULLABLE"
        name        = "delt_tidspunkt"
        type        = "TIMESTAMP"
        description = "Når tiltaket ble delt med bruker"
      },
    ]
  )
  view_query = <<EOF
SELECT
  del_med_bruker.id,
  tiltakstype.tiltakskode,
  tiltakstype.navn AS tiltakstype_navn,
  del_med_bruker.delt_fra_fylke,
  del_med_bruker.delt_fra_enhet,
  del_med_bruker.created_at AS delt_tidspunkt
FROM
  `${var.gcp_project["project"]}.${var.mr_api_datastream_dataset_id}.public_del_med_bruker` del_med_bruker
JOIN
  `${var.gcp_project["project"]}.${var.mr_api_datastream_dataset_id}.public_tiltakstype` tiltakstype
ON
  del_med_bruker.tiltakstype_id = tiltakstype.id
WHERE
  del_med_bruker.delt_fra_fylke IS NOT null
EOF
}

module "mr_api_utdanningsprogram_view" {
  view_id             = "utdanningsprogram_view"
  source              = "../google-bigquery-view"
  deletion_protection = false
  dataset_id          = var.mr_api_datastream_dataset_id
  view_schema = jsonencode(
    [
      {
        mode        = "NULLABLE"
        name        = "id"
        type        = "STRING"
        description = "ID for utdanningsprogrammet"
      },
      {
        mode        = "NULLABLE"
        name        = "navn"
        type        = "STRING"
        description = "Navn på utdanningsprogram"
      },
      {
        mode        = "NULLABLE"
        name        = "nus_koder"
        type        = "JSON"
        description = "Norsk standard for utdanningsgruppering koder"
      },
      {
        mode        = "NULLABLE"
        name        = "programomradekode"
        type        = "STRING"
        description = "Programområdets alfanumeriske kode på 10 posisjoner"
      },
      {
        mode        = "NULLABLE"
        name        = "utdanningsprogram_type"
        type        = "STRING"
        description = "Overordnet type utdanningsprogram"
      },
      {
        mode        = "NULLABLE"
        name        = "opprettet_tidspunkt"
        type        = "TIMESTAMP"
        description = "Når utdanningsprogrammet ble opprettet (i databasen)"
      },
      {
        mode        = "NULLABLE"
        name        = "oppdatert_tidspunkt"
        type        = "TIMESTAMP"
        description = "Når utdanningsprogrammet ble sist oppdatert (i databasen)"
      },
    ]
  )
  view_query = <<EOF
SELECT
  id,
  navn,
  nus_koder,
  programomradekode,
  utdanningsprogram_type,
  created_at as opprettet_tidspunkt,
  updated_at as oppdatert_tidspunkt
FROM
  `${var.gcp_project["project"]}.${var.mr_api_datastream_dataset_id}.public_utdanningsprogram`
EOF
}

module "mr_api_utdanning_view" {
  view_id             = "utdanning_view"
  source              = "../google-bigquery-view"
  deletion_protection = false
  dataset_id          = var.mr_api_datastream_dataset_id
  view_schema = jsonencode(
    [
      {
        mode        = "NULLABLE"
        name        = "id"
        type        = "STRING"
        description = "ID for utdanning"
      },
      {
        mode        = "NULLABLE"
        name        = "navn"
        type        = "STRING"
        description = "Navn på utdanning"
      },
      {
        mode        = "NULLABLE"
        name        = "nus_koder"
        type        = "JSON"
        description = "Norsk standard for utdanningsgruppering koder"
      },
      {
        mode        = "NULLABLE"
        name        = "programomradekode"
        type        = "STRING"
        description = "Programområdets alfanumeriske kode på 10 posisjoner"
      },
      {
        mode        = "NULLABLE"
        name        = "sluttkompetanse"
        type        = "STRING"
        description = "Oppnådd sluttkompetanse ved fullført utdanning"
      },
      {
        mode        = "NULLABLE"
        name        = "opprettet_tidspunkt"
        type        = "TIMESTAMP"
        description = "Når utdanningen ble opprettet (i databasen)"
      },
      {
        mode        = "NULLABLE"
        name        = "oppdatert_tidspunkt"
        type        = "TIMESTAMP"
        description = "Når utdanningen sist ble oppdatert (i databasen)."
      },
    ]
  )
  view_query = <<EOF
SELECT
  id,
  navn,
  nus_koder,
  programomradekode,
  sluttkompetanse,
  created_at as opprettet_tidspunkt,
  updated_at as oppdatert_tidspunkt
FROM
  `${var.gcp_project["project"]}.${var.mr_api_datastream_dataset_id}.public_utdanning`
EOF
}

module "mr_api_gjennomforing_utdanningsprogram_view" {
  view_id             = "gjennomforing_utdanningsprogram_view"
  source              = "../google-bigquery-view"
  deletion_protection = false
  dataset_id          = var.mr_api_datastream_dataset_id
  view_schema = jsonencode(
    [
      {
        mode        = "NULLABLE"
        name        = "gjennomforing_id"
        type        = "STRING"
        description = "ID for gjennomføring"
      },
      {
        mode        = "NULLABLE"
        name        = "utdanningsprogram_id"
        type        = "STRING"
        description = "ID for utdanningsprogram"
      },
      {
        mode        = "NULLABLE"
        name        = "utdanning_id"
        type        = "STRING"
        description = "ID for utdanning"
      },
    ]
  )
  view_query = <<EOF
select
    g.id as gjennomforing_id,
    ok.utdanningsprogram_id,
    oku.utdanning_id
from `${var.gcp_project["project"]}.${var.mr_api_datastream_dataset_id}.public_opplaring_kategorisering` ok
inner join `${var.gcp_project["project"]}.${var.mr_api_datastream_dataset_id}.public_opplaring_kategorisering_utdanning` oku on ok.id = oku.opplaring_kategorisering_id
inner join `${var.gcp_project["project"]}.${var.mr_api_datastream_dataset_id}.public_gjennomforing` g on g.id = ok.id;
EOF
}

module "mr_api_gjennomforing_enkeltplass_godkjenn_okonomi_view" {
  view_id             = "gjennomforing_enkeltplass_godkjenn_okonomi_view"
  source              = "../google-bigquery-view"
  deletion_protection = false
  dataset_id          = var.mr_api_datastream_dataset_id
  view_schema = jsonencode(
    [
      {
        mode        = "NULLABLE"
        name        = "gjennomforing_id"
        type        = "STRING"
        description = "ID for gjennomføring"
      },
      {
        mode        = "NULLABLE"
        name        = "gjennomforing_status"
        type        = "STRING"
        description = "Status for gjennomføring"
      },
      {
        mode        = "NULLABLE"
        name        = "tiltakstype_id"
        type        = "STRING"
        description = "ID til tiltakstypen."
      },
      {
        mode        = "NULLABLE"
        name        = "prismodell_type"
        type        = "STRING"
        description = "Type prismodell"
      },
      {
        mode        = "NULLABLE"
        name        = "totrinnskontroll_type"
        type        = "STRING"
        description = "Type totrinnskontroll"
      },
      {
        mode        = "NULLABLE"
        name        = "totrinnskontroll_status"
        type        = "STRING"
        description = "Totrinnskontroll status"
        }, {
        mode        = "NULLABLE"
        name        = "totrinnskontroll_behandlet_tidspunkt"
        type        = "TIMESTAMP"
        description = "Totrinnskontroll behandlet tidspunkt"
        }, {
        mode        = "NULLABLE"
        name        = "totrinnskontroll_besluttet_tidspunkt"
        type        = "TIMESTAMP"
        description = "Totrinnskontroll besluttet tidspunkt"
      },
      {
        mode        = "NULLABLE"
        name        = "totrinnskontroll_besluttet_av"
        type        = "STRING"
        description = "Hvem besluttet totrinnskontrollen"
      }
    ]
  )
  view_query = <<EOF
with siste_totrinnskontroll as (
    select
        entity_id,
        type,
        status,
        CASE
          WHEN behandlet_av IS NULL THEN NULL
          WHEN behandlet_av = 'Tiltaksadministrasjon' THEN 'Tiltaksadministrasjon'
          WHEN behandlet_av = 'Arena' THEN 'Arena'
          WHEN behandlet_av = 'Arrangor' THEN 'Arrangor'
          ELSE 'NavIdent'
        END AS behandlet_av,
        behandlet_tidspunkt,
        CASE
          WHEN besluttet_av IS NULL THEN NULL
          WHEN besluttet_av = 'Tiltaksadministrasjon' THEN 'Tiltaksadministrasjon'
          WHEN besluttet_av = 'Arena' THEN 'Arena'
          WHEN besluttet_av = 'Arrangor' THEN 'Arrangor'
          ELSE 'NavIdent'
        END AS besluttet_av,
        besluttet_tidspunkt
    from `${var.gcp_project["project"]}.${var.mr_api_datastream_dataset_id}.public_totrinnskontroll`
    where type in ('ENKELTPLASS_OKONOMI', 'ENKELTPLASS_PRISENDRING')
        order by behandlet_tidspunkt desc, id desc
)
select
    g.id as gjennomforing_id,
    g.status as gjennomforing_status,
    g.tiltakstype_id,
    p.prismodell_type,
    tk.type as totrinnskontroll_type,
    tk.status as totrinnskontroll_status,
    tk.behandlet_tidspunkt as totrinnskontroll_behandlet_tidspunkt,
    tk.besluttet_tidspunkt as totrinnskontroll_besluttet_tidspunkt,
    tk.besluttet_av as totrinnskontroll_besluttet_av
from `${var.gcp_project["project"]}.${var.mr_api_datastream_dataset_id}.public_gjennomforing` g
inner join `${var.gcp_project["project"]}.${var.mr_api_datastream_dataset_id}.public_prismodell` p on p.id = g.prismodell_id
inner join siste_totrinnskontroll tk on tk.entity_id = g.id
where g.gjennomforing_type = 'ENKELTPLASS'
order by g.id, tk.behandlet_tidspunkt desc;
EOF
}

module "mr_api_tilsagn_enkeltplass_view" {
  view_id             = "tilsagn_enkeltplass_view"
  source              = "../google-bigquery-view"
  deletion_protection = false
  dataset_id          = var.mr_api_datastream_dataset_id
  view_schema = jsonencode(
    [
      {
        mode        = "NULLABLE"
        name        = "gjennomforing_id"
        type        = "STRING"
        description = "ID for gjennomføring"
      },
      {
        mode        = "NULLABLE"
        name        = "gjennomforing_status"
        type        = "STRING"
        description = "Status for gjennomføring"
      },
      {
        mode        = "NULLABLE"
        name        = "tiltakstype_id"
        type        = "STRING"
        description = "ID til tiltakstypen."
      },
      {
        mode        = "NULLABLE"
        name        = "prismodell_type"
        type        = "STRING"
        description = "Type prismodell"
      },
      {
        mode        = "NULLABLE"
        name        = "tilsagn_id"
        type        = "STRING"
        description = "ID for tilsagn"
      },
      {
        mode        = "NULLABLE"
        name        = "tilsagn_status"
        type        = "STRING"
        description = "Status for tilsagn"
      },
      {
        mode        = "NULLABLE"
        name        = "tilsagn_belop_beregnet"
        type        = "INT64"
        description = "Beregnet beløp for tilsagn"
      },
      {
        mode        = "NULLABLE"
        name        = "tilsagn_belop_brukt"
        type        = "INT64"
        description = "Brukt beløp for tilsagn"
      },
      {
        mode        = "NULLABLE"
        name        = "totrinnskontroll_type"
        type        = "STRING"
        description = "Type totrinnskontroll"
      },

      {
        mode        = "NULLABLE"
        name        = "totrinnskontroll_status"
        type        = "STRING"
        description = "Totrinnskontroll status"
      },
      {
        mode        = "NULLABLE"
        name        = "totrinnskontroll_behandlet_tidspunkt"
        type        = "TIMESTAMP"
        description = "Totrinnskontroll behandlet tidspunkt"
      },
      {
        mode        = "NULLABLE"
        name        = "totrinnskontroll_besluttet_tidspunkt"
        type        = "TIMESTAMP"
        description = "Totrinnskontroll besluttet tidspunkt"
      },
    ]
  )
  view_query = <<EOF
SELECT
    t.gjennomforing_id,
    g.status as gjennomforing_status,
    g.tiltakstype_id,
    p.prismodell_type,
    t.id AS tilsagn_id,
    t.status AS tilsagn_status,
    t.belop_beregnet AS tilsagn_belop_beregnet,
    t.belop_brukt AS tilsagn_belop_brukt,
    tk.type AS totrinnskontroll_type,
    tk.status AS totrinnskontroll_status,
    tk.behandlet_tidspunkt AS totrinnskontroll_behandlet_tidspunkt,
    tk.besluttet_tidspunkt AS totrinnskontroll_besluttet_tidspunkt
FROM `${var.gcp_project["project"]}.${var.mr_api_datastream_dataset_id}.public_tilsagn` AS t
INNER JOIN `${var.gcp_project["project"]}.${var.mr_api_datastream_dataset_id}.public_gjennomforing` AS g
    ON t.gjennomforing_id = g.id
INNER JOIN `${var.gcp_project["project"]}.${var.mr_api_datastream_dataset_id}.public_prismodell` AS p
    ON p.id = g.prismodell_id
INNER JOIN `${var.gcp_project["project"]}.${var.mr_api_datastream_dataset_id}.public_totrinnskontroll` AS tk
    ON tk.entity_id = t.id
WHERE g.gjennomforing_type = 'ENKELTPLASS'
ORDER BY
    t.gjennomforing_id,
    p.prismodell_type,
    t.status,
    tk.type,
    tk.status;
EOF
}

module "mr_api_utbetaling_enkeltplass_view" {
  view_id             = "utbetaling_enkeltplass_view"
  source              = "../google-bigquery-view"
  deletion_protection = false
  dataset_id          = var.mr_api_datastream_dataset_id
  view_schema = jsonencode(
    [
      {
        mode        = "NULLABLE"
        name        = "gjennomforing_id"
        type        = "STRING"
        description = "ID for gjennomføring"
      },
      {
        mode        = "NULLABLE"
        name        = "gjennomforing_status"
        type        = "STRING"
        description = "Status for gjennomføring"
      },
      {
        mode        = "NULLABLE"
        name        = "tiltakstype_id"
        type        = "STRING"
        description = "ID til tiltakstypen."
      },
      {
        mode        = "NULLABLE"
        name        = "prismodell_type"
        type        = "STRING"
        description = "Type prismodell"
      },
      {
        mode        = "NULLABLE"
        name        = "utbetaling_id"
        type        = "STRING"
        description = "ID for utbetaling"
      },
      {
        mode        = "NULLABLE"
        name        = "utbetaling_status"
        type        = "STRING"
        description = "Status for utbetaling"
      },
      {
        mode        = "NULLABLE"
        name        = "utbetaling_tilskuddstype"
        type        = "STRING"
        description = "Tilskuddstype for utbetaling"
      },
      {
        mode        = "NULLABLE"
        name        = "utbetaling_beregning_type"
        type        = "STRING"
        description = "Beregningstype for utbetaling"
      },
    ]
  )
  view_query = <<EOF
SELECT
g.id AS gjennomforing_id,
g.status AS gjennomforing_status,
g.tiltakstype_id,
p.prismodell_type,
u.id AS utbetaling_id,
u.status AS utbetaling_status,
u.tilskuddstype AS utbetaling_tilskuddstype,
u.beregning_type AS utbetaling_beregning_type
FROM `${var.gcp_project["project"]}.${var.mr_api_datastream_dataset_id}.public_utbetaling` AS u
INNER JOIN `${var.gcp_project["project"]}.${var.mr_api_datastream_dataset_id}.public_gjennomforing` AS g
    ON u.gjennomforing_id = g.id
INNER JOIN `${var.gcp_project["project"]}.${var.mr_api_datastream_dataset_id}.public_prismodell` AS p
    ON p.id = g.prismodell_id
WHERE g.gjennomforing_type = 'ENKELTPLASS'
ORDER BY
g.id,
p.prismodell_type,
u.status,
u.tilskuddstype;
EOF
}

module "mr_api_tilskudd_behandling_view" {
  view_id             = "tilskudd_behandling_view"
  source              = "../google-bigquery-view"
  deletion_protection = false
  dataset_id          = var.mr_api_datastream_dataset_id
  view_schema = jsonencode(
    [
      {
        mode        = "NULLABLE"
        name        = "id"
        type        = "STRING"
        description = "ID for tilskudd behandling"
      },
      {
        mode        = "NULLABLE"
        name        = "gjennomforing_id"
        type        = "STRING"
        description = "ID for gjennomføring"
      },
      {
        mode        = "NULLABLE"
        name        = "totrinnskontroll_type"
        type        = "STRING"
        description = "Type totrinnskontroll"
      },
      {
        mode        = "NULLABLE"
        name        = "totrinnskontroll_status"
        type        = "STRING"
        description = "Totrinnskontroll status"
      },
      {
        mode        = "NULLABLE"
        name        = "totrinnskontroll_behandlet_tidspunkt"
        type        = "TIMESTAMP"
        description = "Totrinnskontroll behandlet tidspunkt"
      },
      {
        mode        = "NULLABLE"
        name        = "totrinnskontroll_besluttet_tidspunkt"
        type        = "TIMESTAMP"
        description = "Totrinnskontroll besluttet tidspunkt"
      },
    ]
  )
  view_query = <<EOF
SELECT
  tu.id,
  tu.gjennomforing_id,
  tk.status AS totrinnskontroll_status,
  tk.type AS totrinnskontroll_type,
  tk.behandlet_tidspunkt AS totrinnskontroll_behandlet_tidspunkt,
  tk.besluttet_tidspunkt AS totrinnskontroll_besluttet_tidspunkt
FROM `${var.gcp_project["project"]}.${var.mr_api_datastream_dataset_id}.public_tilskudd_behandling` AS tu
INNER JOIN `${var.gcp_project["project"]}.${var.mr_api_datastream_dataset_id}.public_totrinnskontroll` AS tk
  ON tk.entity_id = tu.id
EOF
}

module "mr_api_tilskudd_vedtak_view" {
  view_id             = "tilskudd_vedtak_view"
  source              = "../google-bigquery-view"
  deletion_protection = false
  dataset_id          = var.mr_api_datastream_dataset_id
  view_schema = jsonencode(
    [
      {
        mode        = "NULLABLE"
        name        = "gjennomforing_id"
        type        = "STRING"
        description = "ID for gjennomføring"
      },
      {
        mode        = "NULLABLE"
        name        = "tiltakstype_id"
        type        = "STRING"
        description = "ID for tiltakstype"
      },
      {
        mode        = "NULLABLE"
        name        = "tilskudd_behandling_id"
        type        = "STRING"
        description = "ID for tilskudd behandling"
      },
      {
        mode        = "NULLABLE"
        name        = "tilskudd_behandling_status"
        type        = "STRING"
        description = "Status for tilskudd behandling"
      },
      {
        mode        = "NULLABLE"
        name        = "tilskudd_vedtak_id"
        type        = "STRING"
        description = "ID for tilskudd vedtak"
      },
      {
        mode        = "NULLABLE"
        name        = "tilskudd_type"
        type        = "STRING"
        description = "Type tilskudd"
      },
      {
        mode        = "NULLABLE"
        name        = "tilskudd_soknad_belop"
        type        = "INT64"
        description = "Søknadsbeløp for tilskudd"
      },
      {
        mode        = "NULLABLE"
        name        = "vedtak_resultat"
        type        = "STRING"
        description = "Resultat av vedtak"
      },
      {
        mode        = "NULLABLE"
        name        = "utbetaling_belop"
        type        = "INT64"
        description = "Utbetalt beløp for tilskudd"
      },
      {
        mode        = "NULLABLE"
        name        = "utbetaling_mottaker"
        type        = "STRING"
        description = "Mottaker av utbetaling for tilskudd"
      },
      {
        mode        = "NULLABLE"
        name        = "bruker_utbetaling_type"
        type        = "STRING"
        description = "Type utbetaling for bruker"
      }
    ]
  )
  view_query = <<EOF
SELECT
  g.id AS gjennomforing_id,
  g.tiltakstype_id,
  tv.tilskudd_behandling_id,
  tb.status AS tilskudd_behandling_status,
  tv.id AS tilskudd_vedtak_id,
  tso.kode tilskudd_type,
  tv.soknad_belop AS tilskudd_soknad_belop,
  tv.vedtak_resultat,
  tv.belop AS utbetaling_belop,
  tv.utbetaling_mottaker,
  tv.bruker_utbetaling_type
FROM
  `${var.gcp_project["project"]}.${var.mr_api_datastream_dataset_id}.public_tilskudd_vedtak`
    tv
INNER JOIN
  `${var.gcp_project["project"]}.${var.mr_api_datastream_dataset_id}.public_tilskudd_behandling`
    tb
  ON tb.id = tv.tilskudd_behandling_id
INNER JOIN
  `${var.gcp_project["project"]}.${var.mr_api_datastream_dataset_id}.public_gjennomforing`
    g
  ON tb.gjennomforing_id = g.id
INNER JOIN
  `${var.gcp_project["project"]}.${var.mr_api_datastream_dataset_id}.public_tilskudd`
    t
  ON t.id = tv.tilskudd_id
INNER JOIN
  `${var.gcp_project["project"]}.${var.mr_api_datastream_dataset_id}.public_tilskudd_opplaering`
    tso
  ON tso.id = t.tilskudd_opplaering_id
ORDER BY tv.tilskudd_behandling_id
EOF
}

module "mr_api_bruker_utbetaling_view" {
  view_id             = "bruker_utbetaling_view"
  source              = "../google-bigquery-view"
  deletion_protection = false
  dataset_id          = var.mr_api_datastream_dataset_id
  view_schema = jsonencode(
    [
      {
        mode        = "NULLABLE"
        name        = "bruker_utbetaling_id"
        type        = "STRING"
        description = "ID for utbetaling til bruker"
      },
      {
        mode        = "NULLABLE"
        name        = "tilskudd_vedtak_id"
        type        = "STRING"
        description = "ID for tilskudd vedtak"
      },
      {
        mode        = "NULLABLE"
        name        = "tiltakskode"
        type        = "STRING"
        description = "Tiltakskode for gjennomføring"
      },
      {
        mode        = "NULLABLE"
        name        = "tilskuddstype"
        type        = "STRING"
        description = "Type tilskudd"
      },
      {
        mode        = "NULLABLE"
        name        = "bruker_utbetaling_type"
        type        = "STRING"
        description = "Type utbetaling for bruker"
      },
      {
        mode        = "NULLABLE"
        name        = "belop"
        type        = "INT64"
        description = "Beløp til utbetaling"
      },
      {
        mode        = "NULLABLE"
        name        = "hel_ved_status"
        type        = "STRING"
        description = "Helved status for utbetalingen"
      },
      {
        mode        = "NULLABLE"
        name        = "besluttet_tidspunkt"
        type        = "TIMESTAMP"
        description = "Besluttet tidspunkt"
      }
    ]
  )
  view_query = <<EOF
SELECT
  bu.id AS bruker_utbetaling_id,
  tilskudd_vedtak_id,
  tiltakskode,
  tilskuddstype,
  tv.bruker_utbetaling_type,
  bu.belop,
  hel_ved_status,
  besluttet_tidspunkt
FROM
  `${var.gcp_project["project"]}.${var.mr_api_datastream_dataset_id}.public_bruker_utbetaling`
    bu
INNER JOIN
  `${var.gcp_project["project"]}.${var.mr_api_datastream_dataset_id}.public_tilskudd_vedtak`
    tv
  ON bu.tilskudd_vedtak_id = tv.id
EOF
}
