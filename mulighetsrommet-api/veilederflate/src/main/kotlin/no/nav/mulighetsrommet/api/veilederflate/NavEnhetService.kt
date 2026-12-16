package no.nav.mulighetsrommet.api.veilederflate

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhetEgenskap
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhetRepository
import no.nav.mulighetsrommet.model.NavEnhetNummer
import java.util.concurrent.TimeUnit

class NavEnhetService(
    private val navEnheter: NavEnhetRepository,
) {
    private val cache: Cache<NavEnhetNummer, NavEnhetDto> = Caffeine.newBuilder()
        .expireAfterWrite(12, TimeUnit.HOURS)
        .maximumSize(500)
        .recordStats()
        .build()

    fun hentEnhet(enhetsnummer: NavEnhetNummer): NavEnhetDto? {
        cache.getIfPresent(enhetsnummer)?.let { return it }

        return navEnheter.get(enhetsnummer)?.toDto()?.also { cache.put(enhetsnummer, it) }
    }

    fun hentOverordnetFylkesenhet(enhetsnummer: NavEnhetNummer): NavEnhetDto? {
        val enheter = navEnheter.getAll().associateBy { it.enhetsnummer }
        var enhet = enheter[enhetsnummer] ?: return null
        val besokt = mutableSetOf<NavEnhetNummer>()
        while (enhet.overordnetEnhet != null) {
            check(besokt.add(enhet.enhetsnummer)) { "Syklus i Nav-enhetskodeverket" }
            enhet = enheter[enhet.overordnetEnhet] ?: return null
        }
        return enhet.enhetsnummer.takeIf { NavEnhetEgenskap.GEOGRAFISK_ENHET in enhet.egenskaper }?.let(::hentEnhet)
    }
}
