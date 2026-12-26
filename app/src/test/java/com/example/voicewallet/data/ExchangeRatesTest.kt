package com.example.voicewallet.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExchangeRatesTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val nbkr = """<?xml version="1.0" encoding="windows-1251"?>
        <CurrencyRates Name="Daily Exchange Rates" Date="24.12.2026">
          <Currency ISOCode="USD"><Nominal>1</Nominal><Value>87,4500</Value></Currency>
          <Currency ISOCode="KZT">
            <Nominal>10</Nominal>
            <Value>1,6000</Value>
          </Currency>
        </CurrencyRates>"""
    private val open = """{"result":"success","time_last_update_unix":1798070400,"rates":{"USD":1,"KGS":87.0,"EUR":0.87,"GBP":0.75}}"""

    @Before fun clear() {
        context.getSharedPreferences("exchange_rates", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun answers(url: String) = when (url) {
        ExchangeRates.NBKR_DAILY_URL -> nbkr
        ExchangeRates.OPEN_API_URL -> open
        else -> null
    }

    @Test fun officialRatesWinAndTheRestComesFromTheOpenApi() = runBlocking {
        val rates = ExchangeRates(context, { true }, ::answers, { 100_000_000 })
        rates.refreshIfStale()
        assertEquals(ExchangeRate("87.45", "2026-12-24", ExchangeRates.SOURCE_NBKR), rates.rate("USD"))
        assertEquals("0.16", rates.rate("KZT")!!.perUnit) // номинал 10 приведён к единице
        assertEquals("100", rates.rate("EUR")!!.perUnit)
        assertEquals(ExchangeRates.SOURCE_OPEN_API, rates.rate("GBP")!!.source)
        assertNull(rates.rate("XXX"))
    }

    @Test fun cacheSurvivesOfflineAndFailedDownloads() = runBlocking {
        ExchangeRates(context, { true }, ::answers, { 100_000_000 }).refreshIfStale()
        var online = false
        var requests = 0
        val later = ExchangeRates(context, { online }, { requests++; null }, { 900_000_000 })
        later.refreshIfStale()
        assertEquals(0, requests)
        online = true
        later.refreshIfStale() // сеть есть, но всё падает
        assertEquals("87.45", later.rate("USD")!!.perUnit)
    }

    @Test fun noCacheAndNoNetworkMeansNoRate() = runBlocking {
        val rates = ExchangeRates(context, { false }, ::answers)
        rates.refreshIfStale()
        assertNull(rates.rate("USD"))
    }

    /** Так выглядит настоящий weekly.xml НБКР: между номиналом и курсом стоит ValidFor. */
    @Test fun weeklyFileWithValidForIsRead() {
        val xml = """<?xml version="1.0" encoding="windows-1251" ?>
<CurrencyRates Name="Weekly Exchange Rates" Date="19.12.2026">
<Currency ISOCode="GBP">
<Nominal>1</Nominal>
<ValidFor>7</ValidFor>
<Value>111,7558</Value>
</Currency>
<Currency ISOCode="UZS">
<Nominal>10</Nominal>
<ValidFor>7</ValidFor>
<Value>0,0719</Value>
</Currency>
</CurrencyRates>"""
        val rates = ExchangeRates.parseNbkr(xml)
        assertEquals(ExchangeRate("111.756", "2026-12-19", ExchangeRates.SOURCE_NBKR), rates["GBP"])
        assertEquals("0.00719", rates["UZS"]!!.perUnit)
    }

    @Test fun brokenAnswersAreIgnored() {
        assertEquals(emptyMap<String, ExchangeRate>(), ExchangeRates.parseNbkr("<html>error</html>"))
        assertEquals(emptyMap<String, ExchangeRate>(), ExchangeRates.parseOpenApi("""{"result":"error"}"""))
    }
}
