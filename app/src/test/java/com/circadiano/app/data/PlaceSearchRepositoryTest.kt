package com.circadiano.app.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceSearchRepositoryTest {
    @Test
    fun `invalid places cannot poison saved solar calculations or hide valid results`() = runBlocking {
        val repository = PlaceSearchRepository {
            """{"results":[
                {"name":"Missing zone","latitude":1,"longitude":2},
                {"name":"Invalid","latitude":1,"longitude":2,"timezone":"Unknown/City"},
                {"name":"Outside","latitude":91,"longitude":0,"timezone":"UTC"},
                {"name":"Valid","latitude":0,"longitude":0,"timezone":"UTC"}
            ]}"""
        }
        assertEquals("Valid", repository.search("city").getOrThrow().single().displayName)
    }

    @Test
    fun `place search uses bounded shared client and provider timezone`() = runBlocking {
        var requestedUrl = ""
        val repository = PlaceSearchRepository { url ->
            requestedUrl = url
            """{"results":[{"name":"São Paulo","admin1":"São Paulo","country":"Brazil","latitude":-23.55,"longitude":-46.63,"timezone":"America/Sao_Paulo"}]}"""
        }

        val result = repository.search("São Paulo").getOrThrow().single()

        assertTrue("name=S%C3%A3o+Paulo" in requestedUrl)
        assertEquals("America/Sao_Paulo", result.timeZoneId)
        assertEquals("São Paulo, Brazil", result.displayName)
    }
}
