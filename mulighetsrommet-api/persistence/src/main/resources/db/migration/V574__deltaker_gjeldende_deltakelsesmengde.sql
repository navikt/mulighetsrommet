drop view if exists view_deltaker;

alter table deltaker
    add column deltakelsesprosent real,
    add column dager_per_uke real;
