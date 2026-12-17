-- Hindrer at endringer fra forrige versjon under utrulling går tapt i overføringen til enkeltplass_okonomi
lock table enkeltplass_prisendring in access exclusive mode;
lock table totrinnskontroll in share mode;

create table enkeltplass_okonomi
(
    gjennomforing_id                uuid primary key references gjennomforing (id),
    totrinnskontroll_id             uuid not null unique references totrinnskontroll (id),
    prisendring_totrinnskontroll_id uuid unique references totrinnskontroll (id),
    prisendring_prismodell_id       uuid references prismodell (id),
    check ((prisendring_totrinnskontroll_id is null) = (prisendring_prismodell_id is null)),
    check (prisendring_totrinnskontroll_id <> totrinnskontroll_id)
);

insert into enkeltplass_okonomi (gjennomforing_id,
                                 totrinnskontroll_id,
                                 prisendring_totrinnskontroll_id,
                                 prisendring_prismodell_id)
select gjennomforing.id, okonomi.id, prisendring.totrinnskontroll_id, prisendring.prismodell_id
from gjennomforing
         join lateral (select totrinnskontroll.id
                       from totrinnskontroll
                       where totrinnskontroll.entity_id = gjennomforing.id
                         and totrinnskontroll.type = 'ENKELTPLASS_OKONOMI'
                       order by totrinnskontroll.behandlet_tidspunkt desc
                       limit 1) okonomi on true
         left join lateral (select enkeltplass_prisendring.totrinnskontroll_id, enkeltplass_prisendring.prismodell_id
                            from enkeltplass_prisendring
                            where enkeltplass_prisendring.gjennomforing_id = gjennomforing.id
                            order by enkeltplass_prisendring.created_at desc
                            limit 1) prisendring on true
where gjennomforing.gjennomforing_type = 'ENKELTPLASS';

drop table enkeltplass_prisendring;
