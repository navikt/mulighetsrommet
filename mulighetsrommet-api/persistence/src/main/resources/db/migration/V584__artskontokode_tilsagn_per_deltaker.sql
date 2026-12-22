update gjennomforing
set artskontokode = 'ENKELTPLASS_' || tiltakstype.tiltakskode
from prismodell, tiltakstype
where gjennomforing.gjennomforing_type = 'AVTALE'
  and gjennomforing.prismodell_id = prismodell.id
  and gjennomforing.tiltakstype_id = tiltakstype.id
  and prismodell.prismodell_type = 'TILSAGN_PER_DELTAKER'
  and tiltakstype.tiltakskode in (
    'ARBEIDSMARKEDSOPPLAERING',
    'FAG_OG_YRKESOPPLAERING',
    'NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV',
    'STUDIESPESIALISERING'
  )
  and gjennomforing.artskontokode is distinct from 'ENKELTPLASS_' || tiltakstype.tiltakskode;
