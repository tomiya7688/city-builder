package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/*
{
  "責務": { "TransitNetworkTest": "公共交通の路線登録・定員付き乗降・乗換停留所判定を検証する" }
}
*/
final class TransitNetworkTest {
    /*
    {
      "責務": { "handlesBoardingAlightingAndCapacity": "定員内での乗降と満員拒否・二重乗車拒否を確かめる" }
    }
    */
    @Test
    fun handlesBoardingAlightingAndCapacity() {
        val network = TransitNetwork()
        val lineId = TransitLineId(1L)
        network.registerLine(
            TransitLine(
                id = lineId,
                mode = TransitMode.BUS,
                stops = listOf(TransitStopId(1L), TransitStopId(2L), TransitStopId(3L)),
                vehicleCapacity = 2,
            ),
        )

        val c1 = CitizenId(1L)
        val c2 = CitizenId(2L)
        val c3 = CitizenId(3L)
        assertTrue(network.board(lineId, c1))
        assertFalse(network.board(lineId, c1))
        assertTrue(network.board(lineId, c2))
        assertFalse(network.board(lineId, c3))
        assertEquals(2, network.passengerCount(lineId))

        assertTrue(network.alight(lineId, c1))
        assertFalse(network.alight(lineId, c1))
        assertTrue(network.board(lineId, c3))
        assertEquals(2, network.passengerCount(lineId))
    }

    /*
    {
      "責務": { "findsTransferStopsAndServingLines": "2 路線間の共通乗換停留所と停留所ごとの路線一覧を確かめる" }
    }
    */
    @Test
    fun findsTransferStopsAndServingLines() {
        val network = TransitNetwork()
        val bus = TransitLineId(1L)
        val rail = TransitLineId(2L)
        val hub = TransitStopId(10L)
        network.registerLine(TransitLine(bus, TransitMode.BUS, listOf(TransitStopId(1L), hub), 40))
        network.registerLine(TransitLine(rail, TransitMode.RAIL, listOf(hub, TransitStopId(20L)), 120))

        assertEquals(listOf(hub), network.transferStops(bus, rail))
        assertEquals(listOf(bus, rail), network.linesServing(hub))
    }

    /*
    {
      "責務": { "rejectsInvalidLinesAndDuplicateIds": "停留所不足・重複・定員0・路線ID重複を拒否することを確かめる" }
    }
    */
    @Test
    fun rejectsInvalidLinesAndDuplicateIds() {
        assertThrows(IllegalArgumentException::class.java) {
            TransitLine(TransitLineId(1L), TransitMode.BUS, listOf(TransitStopId(1L)), 10)
        }
        assertThrows(IllegalArgumentException::class.java) {
            TransitLine(TransitLineId(1L), TransitMode.BUS, listOf(TransitStopId(1L), TransitStopId(1L)), 10)
        }
        assertThrows(IllegalArgumentException::class.java) {
            TransitLine(TransitLineId(1L), TransitMode.BUS, listOf(TransitStopId(1L), TransitStopId(2L)), 0)
        }

        val network = TransitNetwork()
        val line = TransitLine(TransitLineId(1L), TransitMode.BUS, listOf(TransitStopId(1L), TransitStopId(2L)), 10)
        network.registerLine(line)
        assertThrows(IllegalArgumentException::class.java) { network.registerLine(line) }
    }
}
