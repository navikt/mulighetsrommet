# ADR: Egen prismodell for tilsagn per deltaker

## Status

Akseptert

## Kontekst

På enkelte opplæringstiltak kjøper Nav enkeltplasser under en avtale. Plassene og kostnadene skal vises som enkeltplasser i Planning, sammen med enkeltplasser uten rammeavtale. Tidligere ble tilsagn knyttet til deltakere ved å krysse av for dette på prismodellen «Annen avtalt pris». Avkrysningen beskrev ikke bare hvordan tilsagnet skulle registreres: den skilte også mellom to måter å klassifisere plasser og kostnader på.

`artskontokode` lagres på gjennomføringene og deles til datavarehuset (DVH) i `DatavarehusTiltakV1`. DVH bruker koden ved opptelling av plasser som rapporteres til OeBS/Planning. Artskontoen for et tilsagn utledes blant annet fra gjennomføringens prismodell når bestillingen legges i utboksen etter godkjenning i totrinnskontrollen. Det er derfor viktig at plassene og de tilhørende tilsagnene havner på samme artskonto. Ellers vil snittpris per plass bli beregnet feil i Planning.

## Beslutning

«Tilsagn per deltaker» (`TILSAGN_PER_DELTAKER`, vist som «Tilsagn skal knyttes til deltaker») er en egen prismodell for opplæringstiltak som gjennomføres som enkeltplasser under en avtale. Et tilsagn må knyttes til minst én deltaker på gjennomføringen. Arrangøren kan velge hvilket tilsagn et digitalt utbetalingskrav gjelder. Prismodellen beholder den manuelle prisberegningen slik som for «Annen avtalt pris».

For tilsagn med periodestart fra og med 2027 brukes samme artskonto som for enkeltplasser; for tidligere periodestart brukes den ordinære artskontoen for avtaletiltaket. Ved omleggingen etterfylles artskontokoden ut fra gjeldende prismodell, og berørte gjennomføringer publiseres på nytt til DVH. Deretter utledes artskontokoden fra valgt prismodell ved opprettelse og redigering av gjennomføringen.

En gjennomføring kan bytte til eller fra «Tilsagn per deltaker» så lenge det ikke finnes tilsagn og ingen deltakere har deltatt. Om en deltaker har deltatt, avgjøres ut fra siste lagrede deltakerstatus etter samme regel som ved utbetaling.

## Konsekvenser

- Prismodellen er kilden til om deltaker må velges på tilsagnet.
- Feil valg av prismodell kan rettes før noen har deltatt, så lenge det ikke finnes tilsagn. Etter oppmøte eller når det finnes tilsagn, kan et bytte berøre plasser eller kostnader som allerede er knyttet til den gamle artskontoen.
- DVH mottar én lagret artskontokode per gjennomføring, ikke en kode per tilsagnsperiode. Denne valideringsendringen endrer ingen historiske gjennomføringer eller tilsagn. Etterfylling av artskontokoder håndteres separat fra valideringen.

## Referanser

- [ADR 002: Skille mellom tiltakets domenemodell og økonomisk kontering](002_Skille_mellom_domenemodell_og_kontering.md)
- [Innføring av egen prismodell](https://github.com/navikt/mulighetsrommet/pull/8720), [låsing av bytte](https://github.com/navikt/mulighetsrommet/pull/8727) og [enkeltplassens artskonto for tilsagn](https://github.com/navikt/mulighetsrommet/pull/8752)
