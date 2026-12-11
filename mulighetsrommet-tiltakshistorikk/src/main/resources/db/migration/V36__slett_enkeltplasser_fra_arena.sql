delete from arena_deltaker
using arena_gjennomforing, tiltakstype
where arena_deltaker.arena_gjennomforing_id = arena_gjennomforing.id
  and arena_gjennomforing.tiltakstype_id = tiltakstype.tiltakstype_id
  and tiltakstype.tiltakskode in (
      'ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING',
      'ENKELTPLASS_FAG_OG_YRKESOPPLAERING',
      'HOYERE_UTDANNING'
  );

delete from arena_gjennomforing
using tiltakstype
where arena_gjennomforing.tiltakstype_id = tiltakstype.tiltakstype_id
  and tiltakstype.tiltakskode in (
      'ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING',
      'ENKELTPLASS_FAG_OG_YRKESOPPLAERING',
      'HOYERE_UTDANNING'
  );
