package com.photoorganizer.app.domain.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudClusterAndConnectionTest {

    @Test
    fun parsesFencedAutoClusterNewCategoryProposals() {
        val raw = """
            好的，我为你发现了两个新主题分类：
            ```json
            {
              "proposals": [
                {
                  "name": "咖啡探店",
                  "description": "精品咖啡拉花、甜品与店铺氛围照",
                  "keywords": ["咖啡", "拿铁", "拉花", "甜品"],
                  "slots": ["#01", "#04", "#09", "#04"]
                },
                {
                  "name": "装修灵感",
                  "description": "软装、灯光、家具与瓷砖配色参考",
                  "keywords": "软装,灯光,家具,瓷砖",
                  "slots": [2, 6, 12, 99]
                },
                {
                  "name": "空分类无效项",
                  "description": "没有匹配槽位应被过滤",
                  "slots": []
                }
              ]
            }
            ```
        """.trimIndent()

        val proposals = CloudContactSheetParser.parseClusterProposals(raw, maxSlots = 16)
        assertEquals(2, proposals.size)

        assertEquals("咖啡探店", proposals[0].categoryName)
        assertEquals(listOf(1, 4, 9), proposals[0].slotNumbers)
        assertTrue(proposals[0].keywords.contains("拿铁"))

        assertEquals("装修灵感", proposals[1].categoryName)
        assertEquals(listOf(2, 6, 12), proposals[1].slotNumbers)
        assertEquals(listOf("软装", "灯光", "家具", "瓷砖"), proposals[1].keywords)
    }

    @Test
    fun parsesConnectionTestResponsesFor200And401AndNetworkError() {
        val ok = CloudContactSheetParser.parseConnectionTestResponse(
            httpCode = 200,
            responseBody = """{"id":"chatcmpl-123","choices":[{"message":{"content":"ok"}}]}"""
        )
        assertTrue(ok.success)
        assertEquals(200, ok.httpCode)
        assertTrue(ok.message.contains("连接成功"))

        val unauthorized = CloudContactSheetParser.parseConnectionTestResponse(
            httpCode = 401,
            responseBody = """{"error":{"message":"Incorrect API key provided"}}"""
        )
        assertFalse(unauthorized.success)
        assertEquals(401, unauthorized.httpCode)
        assertTrue(unauthorized.message.contains("认证失败"))
        assertTrue(unauthorized.message.contains("Incorrect API key"))

        val notFound = CloudContactSheetParser.parseConnectionTestResponse(
            httpCode = 404,
            responseBody = """{"error":{"message":"Model not found"}}"""
        )
        assertFalse(notFound.success)
        assertEquals(404, notFound.httpCode)
        assertTrue(notFound.message.contains("404"))

        val netErr = CloudContactSheetParser.parseConnectionTestResponse(
            httpCode = null,
            responseBody = null,
            exceptionMessage = "Unable to resolve host"
        )
        assertFalse(netErr.success)
        assertNull(netErr.httpCode)
        assertTrue(netErr.message.contains("网络连接失败"))
        assertTrue(netErr.message.contains("Unable to resolve host"))
    }
}
