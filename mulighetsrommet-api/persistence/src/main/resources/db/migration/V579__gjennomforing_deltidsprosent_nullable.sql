alter table gjennomforing
    alter column deltidsprosent drop not null;

update gjennomforing
set deltidsprosent = null
from tiltakstype
where gjennomforing.tiltakstype_id = tiltakstype.id
  and gjennomforing.gjennomforing_type = 'AVTALE'
  and tiltakstype.tiltakskode not in ('JOBBKLUBB',
                                      'ARBEIDSMARKEDSOPPLAERING',
                                      'FAG_OG_YRKESOPPLAERING',
                                      'GRUPPE_ARBEIDSMARKEDSOPPLAERING',
                                      'GRUPPE_FAG_OG_YRKESOPPLAERING',
                                      'HOYERE_UTDANNING',
                                      'HOYERE_YRKESFAGLIG_UTDANNING',
                                      'NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV',
                                      'STUDIESPESIALISERING');

update gjennomforing
set deltidsprosent = (select deltaker.deltakelsesprosent
                      from deltaker
                      where deltaker.gjennomforing_id = gjennomforing.id)
where gjennomforing.gjennomforing_type = 'ENKELTPLASS';
