alter table komet_deltaker
    rename column prosent_stilling to deltakelsesprosent;

alter table komet_deltaker
    add column deltakelsesmengder jsonb not null default '[]';
