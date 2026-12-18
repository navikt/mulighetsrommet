update gjennomforing
set status = 'ENKELTPLASS_SOKT_INN'
where gjennomforing_type = 'ENKELTPLASS'
  and status = 'ENKELTPLASS_UTKAST_TIL_PAMELDING'
  and exists (select 1
              from deltaker
              where deltaker.gjennomforing_id = gjennomforing.id
                and deltaker.status_type = 'SOKT_INN');
