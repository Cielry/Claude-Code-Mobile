package com.lyuan.cc.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class WorkbenchNamingTest {

    @Test
    fun startsAtOneWhenEmpty() {
        assertEquals("终端 1", WorkbenchNaming.nextTitle(emptyList()))
    }

    @Test
    fun usesHighestNumberPlusOne() {
        assertEquals(
            "终端 4",
            WorkbenchNaming.nextTitle(listOf("终端 1", "终端 3", "终端 2")),
        )
    }

    @Test
    fun ignoresCustomTitles() {
        assertEquals(
            "终端 2",
            WorkbenchNaming.nextTitle(listOf("我的终端", "终端 1", "build")),
        )
    }

    @Test
    fun continuesAfterHighestNumber() {
        assertEquals(
            "终端 4",
            WorkbenchNaming.nextTitle(listOf("终端 1", "终端 3")),
        )
    }

    }