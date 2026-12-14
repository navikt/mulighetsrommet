-- sletter totrinnskontroll som har blitt etterlatt etter sletting av entities
delete
from totrinnskontroll t
where (t.type in ('TILSAGN_OPPRETTELSE', 'TILSAGN_ANNULLERING', 'TILSAGN_OPPGJOR')
    and not exists (select 1 from tilsagn where id = t.entity_id))
   or (t.type = 'UTBETALING_LINJE_OPPRETTELSE'
    and not exists (select 1 from utbetaling_linje where id = t.entity_id))
   or (t.type = 'UTBETALING_AVBRYTELSE'
    and not exists (select 1 from utbetaling where id = t.entity_id))
   or (t.type in ('ENKELTPLASS_OKONOMI', 'ENKELTPLASS_PRISENDRING')
    and not exists (select 1 from gjennomforing where id = t.entity_id))
   or (t.type in ('TILSKUDD_OPPRETTELSE', 'TILSKUDD_OPPHOR')
    and not exists (select 1 from tilskudd_behandling where id = t.entity_id));

-- sletter endringshistorikk som har blitt etterlatt etter sletting av entities
delete
from endringshistorikk e
where (e.document_class = 'GJENNOMFORING'
    and not exists (select 1 from gjennomforing where id = e.document_id))
   or (e.document_class = 'TILSAGN'
    and not exists (select 1 from tilsagn where id = e.document_id))
   or (e.document_class = 'UTBETALING'
    and not exists (select 1 from utbetaling where id = e.document_id));
