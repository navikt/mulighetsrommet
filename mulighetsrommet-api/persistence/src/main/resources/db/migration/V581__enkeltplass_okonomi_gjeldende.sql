-- En prisendring er bare ventende så lenge den kan besluttes. Eldre rader kan peke på avsluttede kontroller.
update enkeltplass_okonomi
set prisendring_totrinnskontroll_id = null,
    prisendring_prismodell_id       = null
from totrinnskontroll prisendring
where prisendring.id = enkeltplass_okonomi.prisendring_totrinnskontroll_id
  and prisendring.status not in ('TIL_BEHANDLING', 'SATT_PA_VENT');

-- Gjeldende økonomi er kontrollen bak gjeldende pris, også når prisen kom fra en godkjent prisendring.
update enkeltplass_okonomi
set totrinnskontroll_id = godkjent.id
from totrinnskontroll gjeldende,
     lateral (select totrinnskontroll.id
              from totrinnskontroll
              where totrinnskontroll.entity_id = gjeldende.entity_id
                and totrinnskontroll.type in ('ENKELTPLASS_OKONOMI', 'ENKELTPLASS_PRISENDRING')
                and totrinnskontroll.status = 'GODKJENT'
              order by totrinnskontroll.besluttet_tidspunkt desc
              limit 1) godkjent
where gjeldende.id = enkeltplass_okonomi.totrinnskontroll_id
  and gjeldende.status = 'GODKJENT'
  and godkjent.id <> gjeldende.id;
