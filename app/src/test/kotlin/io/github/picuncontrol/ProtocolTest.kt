package io.github.picuncontrol

import io.github.picuncontrol.protocol.Protocol
import io.github.picuncontrol.protocol.Protocol.Family
import io.github.picuncontrol.protocol.toHex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ProtocolTest {
  @Test fun crcCheckValues() {
    assertEquals(0xA1, Protocol.crc8Maxim("123456789".toByteArray()))
    assertEquals(0xBB3D, Protocol.crc16Arc("123456789".toByteArray()))
  }

  @Test fun familyAVectorsFromSpec() {
    assertEquals("FCFA017801D8", Protocol.legacy(0x78, 1).toHex())
    assertEquals("FCFA01780086", Protocol.legacy(0x78, 0).toHex())
    assertEquals("FCFA0078BE", Protocol.legacy(0x78).toHex())
  }

  @Test fun familyBVectorsFromSpec() {
    assertEquals("010B0201000135A8", Protocol.an03(0x01, 0x0B, 0x02, 1).toHex())
    assertEquals("010B02010000F468", Protocol.an03(0x01, 0x0B, 0x02, 0).toHex())
    assertEquals("010B0100006E24", Protocol.an03(0x01, 0x0B, 0x01).toHex())
  }

  @Test fun parsesFamilyAReply() {
    val reply = Protocol.parse("FCFA04740150014B2F".hexBytes())
    assertNotNull(reply)
    assertEquals(Family.A, reply!!.family)
    assertEquals("74", reply.command)
    assertEquals("0150014B", reply.payload.toHex())
  }

  @Test fun parsesFamilyBReply() {
    val reply = Protocol.parse("010B0101000135EC".hexBytes())
    assertNotNull(reply)
    assertEquals(Family.B, reply!!.family)
    assertEquals("010B01", reply.command)
    assertEquals("01", reply.payload.toHex())
  }

  @Test fun dropsBadCrc() {
    assertNull(Protocol.parse("FCFA017801D9".hexBytes()))
    assertNull(Protocol.parse("010B0201000135A9".hexBytes()))
  }

  @Test fun dropsWrongLength() {
    // Claims two payload bytes but contains one.
    assertNull(Protocol.parse("FCFA027801D8".hexBytes()))
    // Family B claims 2 payload bytes but contains 1.
    assertNull(Protocol.parse("010B0202000135A8".hexBytes()))
  }

  @Test fun dropsGarbage() {
    assertNull(Protocol.parse(byteArrayOf()))
    assertNull(Protocol.parse(byteArrayOf(1, 2, 3)))
    assertNull(Protocol.parse("FFFFFFFF".hexBytes()))
  }

  @Test fun tableCrcMatchesBitwiseReference() {
    // Reference: the original bit-by-bit implementations.
    fun crc8Ref(bytes: ByteArray): Int {
      var crc = 0
      for (b in bytes) {
        crc = crc xor (b.toInt() and 0xFF)
        repeat(8) { crc = if (crc and 1 != 0) (crc ushr 1) xor 0x8C else crc ushr 1 }
      }
      return crc and 0xFF
    }
    fun crc16Ref(bytes: ByteArray): Int {
      var crc = 0
      for (b in bytes) {
        crc = crc xor (b.toInt() and 0xFF)
        repeat(8) { crc = if (crc and 1 != 0) (crc ushr 1) xor 0xA001 else crc ushr 1 }
      }
      return crc and 0xFFFF
    }
    val all = ByteArray(256) { it.toByte() }
    for (n in 0..all.size) {
      val slice = all.copyOf(n)
      assertEquals(crc8Ref(slice), Protocol.crc8Maxim(slice))
      assertEquals(crc16Ref(slice), Protocol.crc16Arc(slice))
      assertEquals(crc8Ref(slice), Protocol.crc8Maxim(slice.map { it.toInt() and 0xFF }.toIntArray()))
      assertEquals(crc16Ref(slice), Protocol.crc16Arc(slice.map { it.toInt() and 0xFF }.toIntArray()))
    }
  }

  @Test fun crcOverSubRange() {
    val framed = "00313233343536373839FF".hexBytes()
    assertEquals(0xA1, Protocol.crc8Maxim(framed, 1, framed.size - 1))
    assertEquals(0xBB3D, Protocol.crc16Arc(framed, 1, framed.size - 1))
  }

  @Test fun hexFormatting() {
    assertEquals("", byteArrayOf().toHex())
    assertEquals("00FF7F80", "00FF7F80".hexBytes().toHex())
    assertEquals("FC FA 00", "FCFA00".hexBytes().toHex(" "))
  }

  @Test fun parsedCommandIsUpperCaseHex() {
    assertEquals("7C", Protocol.parse(Protocol.legacy(0x7C, 1))!!.command)
    assertEquals("010C02", Protocol.parse(Protocol.an03(0x01, 0x0C, 0x02, 1))!!.command)
  }

  @Test fun deviceInformationStrings() {
    assertEquals("JL7016", Protocol.parseInfoString("JL7016\u0000\u0000".toByteArray()))
    assertEquals("V1.2.3", Protocol.parseInfoString(" V1.2.3\r\n".toByteArray()))
    assertNull(Protocol.parseInfoString("\u0000\u0000".toByteArray()))
    assertNull(Protocol.parseInfoString(null))
  }

  @Test fun shortUuidForSigAndVendorUuids() {
    assertEquals("180A", Protocol.shortUuid(Protocol.DEVICE_INFO_SERVICE))
    assertEquals("2A26", Protocol.shortUuid(Protocol.FIRMWARE_REVISION))
    assertEquals("0000ECD0-22ED-CCDB-79C7-71482B33C801", Protocol.shortUuid(Protocol.SERVICE))
  }

  @Test fun replyEqualityUsesContent() {
    val a = Protocol.parse("FCFA017801D8".hexBytes())
    val b = Protocol.parse("FCFA017801D8".hexBytes())
    assertEquals(a, b)
  }
}

fun String.hexBytes(): ByteArray {
  require(length % 2 == 0) { "odd hex length" }
  return ByteArray(length / 2) { i -> substring(i * 2, i * 2 + 2).toInt(16).toByte() }
}
