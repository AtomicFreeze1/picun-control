package io.github.picuncontrol.protocol

import java.util.UUID

/**
 * Picun earbud BLE protocol, reverse-engineered from the official app
 * (Picun Audio 3.5.8 / 4.8.7, plugins/BluetoothPlugin.js).
 *
 * Two framings exist; the family is selected from the BLE advertisement
 * (see [Advertisement]) and can be confirmed by the first valid reply.
 *
 * This file is pure Kotlin: no Android imports, no I/O.
 * Every builder has a known-byte test in `ProtocolTest` / `CommandsTest`.
 */
object Protocol {
  val SERVICE: UUID = UUID.fromString("0000ECD0-22ED-CCDB-79C7-71482B33C801")
  val NOTIFY: UUID = UUID.fromString("0000ECD1-22ED-CCDB-79C7-71482B33C801")
  val WRITE: UUID = UUID.fromString("0000ECD2-22ED-CCDB-79C7-71482B33C801")
  val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

  /** Standard Bluetooth SIG Battery Service / Battery Level (0x180F / 0x2A19), if a device offers it. */
  val BATTERY_SERVICE: UUID = UUID.fromString("0000180F-0000-1000-8000-00805f9b34fb")
  val BATTERY_LEVEL: UUID = UUID.fromString("00002A19-0000-1000-8000-00805f9b34fb")

  /** Standard Device Information Service (0x180A) and the read-only fields we show. */
  val DEVICE_INFO_SERVICE: UUID = UUID.fromString("0000180A-0000-1000-8000-00805f9b34fb")
  val MANUFACTURER_NAME: UUID = UUID.fromString("00002A29-0000-1000-8000-00805f9b34fb")
  val MODEL_NUMBER: UUID = UUID.fromString("00002A24-0000-1000-8000-00805f9b34fb")
  val FIRMWARE_REVISION: UUID = UUID.fromString("00002A26-0000-1000-8000-00805f9b34fb")
  val HARDWARE_REVISION: UUID = UUID.fromString("00002A27-0000-1000-8000-00805f9b34fb")
  val SOFTWARE_REVISION: UUID = UUID.fromString("00002A28-0000-1000-8000-00805f9b34fb")

  /** Device Information strings are UTF-8, sometimes NUL-padded. Blank values become null. */
  fun parseInfoString(value: ByteArray?): String? =
    value?.toString(Charsets.UTF_8)?.trim('\u0000', ' ', '\n', '\r')?.takeIf { it.isNotEmpty() }

  private const val SIG_BASE_SUFFIX = "-0000-1000-8000-00805f9b34fb"

  /** "0000180a-0000-1000-8000-00805f9b34fb" -> "180A"; vendor UUIDs stay complete (upper case). */
  fun shortUuid(uuid: UUID): String {
    val text = uuid.toString()
    return if (text.startsWith("0000") && text.endsWith(SIG_BASE_SUFFIX)) {
      text.substring(4, 8).uppercase()
    } else {
      text.uppercase()
    }
  }

  /** Battery Level characteristic value: one byte, 0–100 %. Anything else is invalid. */
  fun parseBatteryLevel(value: ByteArray?): Int? =
    value?.takeIf { it.isNotEmpty() }?.let { it[0].toInt() and 0xFF }?.takeIf { it in 0..100 }

  enum class Family { A, B }

  /** A decoded, CRC-validated notification from the earbuds. */
  class Reply(
    val family: Family,
    /** Family A: two hex digits. Family B: group+cmd+op, six hex digits. */
    val command: String,
    val payload: ByteArray,
  ) {
    fun u8(index: Int): Int = if (index in payload.indices) payload[index].toInt() and 0xFF else 0

    val size: Int get() = payload.size

    override fun equals(other: Any?): Boolean =
      other is Reply && family == other.family && command == other.command && payload.contentEquals(other.payload)

    override fun hashCode(): Int =
      (family.hashCode() * 31 + command.hashCode()) * 31 + payload.contentHashCode()

    override fun toString(): String = "${family.name}:$command ${payload.toHex()}"
  }

  // ---------------------------------------------------------------- builders

  /** Family A ("0001" devices): FC FA <len> <cmd> <data…> <crc8-maxim>. */
  fun legacy(cmd: Int, vararg data: Int): ByteArray = legacy(cmd, data.toBytes())

  fun legacy(cmd: Int, data: ByteArray): ByteArray {
    require(cmd in 0..0xFF) { "cmd out of range" }
    require(data.size <= 0xFF) { "Family A payload too long" }
    val body = ByteArray(4 + data.size)
    body[0] = 0xFC.toByte()
    body[1] = 0xFA.toByte()
    body[2] = data.size.toByte()
    body[3] = cmd.toByte()
    data.copyInto(body, 4)
    return body + crc8Maxim(body).toByte()
  }

  /** Family B ("01" devices, "AN03"): <group> <cmd> <op> <len lo> <len hi> <data…> <crc16-arc lo> <hi>. */
  fun an03(group: Int, cmd: Int, op: Int, vararg data: Int): ByteArray = an03(group, cmd, op, data.toBytes())

  fun an03(group: Int, cmd: Int, op: Int, data: ByteArray): ByteArray {
    require(group in 0..0xFF && cmd in 0..0xFF && op in 0..0xFF) { "byte out of range" }
    require(data.size <= 0xFFFF) { "Family B payload too long" }
    val body = ByteArray(5 + data.size)
    body[0] = group.toByte()
    body[1] = cmd.toByte()
    body[2] = op.toByte()
    body[3] = (data.size and 0xFF).toByte()
    body[4] = ((data.size ushr 8) and 0xFF).toByte()
    data.copyInto(body, 5)
    val crc = crc16Arc(body)
    return body + (crc and 0xFF).toByte() + ((crc ushr 8) and 0xFF).toByte()
  }

  // ---------------------------------------------------------------- parser

  /**
   * Parses and validates a notification. Returns null for anything that is not
   * an exact-length, CRC-correct frame. The official app never checks the CRC;
   * we deliberately do (PLAN.md safety rules).
   *
   * Works directly on the byte array (no boxing), because it runs for every
   * notification on the Binder thread.
   */
  fun parse(bytes: ByteArray): Reply? {
    if (bytes.size < 5) return null
    return if (bytes.u(0) == 0xFC && bytes.u(1) == 0xFA) parseLegacy(bytes) else parseAn03(bytes)
  }

  private fun parseLegacy(b: ByteArray): Reply? {
    val len = b.u(2)
    if (b.size != 4 + len + 1) return null
    if (crc8Maxim(b, 0, b.size - 1) != b.u(b.size - 1)) return null
    return Reply(Family.A, hex2(b.u(3)), b.copyOfRange(4, 4 + len))
  }

  private fun parseAn03(b: ByteArray): Reply? {
    if (b.size < 7) return null
    val len = b.u(3) or (b.u(4) shl 8)
    if (b.size != 5 + len + 2) return null
    val expected = crc16Arc(b, 0, b.size - 2)
    if (b.u(b.size - 2) != (expected and 0xFF) || b.u(b.size - 1) != ((expected ushr 8) and 0xFF)) return null
    return Reply(Family.B, hex2(b.u(0)) + hex2(b.u(1)) + hex2(b.u(2)), b.copyOfRange(5, 5 + len))
  }

  // ---------------------------------------------------------------- checksums

  /** Lookup tables: same polynomials as the bitwise definitions below, 8x fewer steps. */
  private val CRC8_TABLE = IntArray(256) { i ->
    var crc = i
    repeat(8) { crc = if (crc and 1 != 0) (crc ushr 1) xor 0x8C else crc ushr 1 }
    crc and 0xFF
  }

  private val CRC16_TABLE = IntArray(256) { i ->
    var crc = i
    repeat(8) { crc = if (crc and 1 != 0) (crc ushr 1) xor 0xA001 else crc ushr 1 }
    crc and 0xFFFF
  }

  /** CRC-8/MAXIM (Dallas 1-Wire), poly 0x31 reflected, init 0, no final XOR. */
  fun crc8Maxim(bytes: ByteArray, from: Int = 0, to: Int = bytes.size): Int {
    var crc = 0
    for (i in from until to) crc = CRC8_TABLE[(crc xor bytes[i].toInt()) and 0xFF]
    return crc
  }

  fun crc8Maxim(bytes: IntArray): Int {
    var crc = 0
    for (value in bytes) crc = CRC8_TABLE[(crc xor value) and 0xFF]
    return crc
  }

  /** CRC-16/ARC, poly 0x8005 reflected, init 0, no final XOR. */
  fun crc16Arc(bytes: ByteArray, from: Int = 0, to: Int = bytes.size): Int {
    var crc = 0
    for (i in from until to) crc = (crc ushr 8) xor CRC16_TABLE[(crc xor bytes[i].toInt()) and 0xFF]
    return crc and 0xFFFF
  }

  fun crc16Arc(bytes: IntArray): Int {
    var crc = 0
    for (value in bytes) crc = (crc ushr 8) xor CRC16_TABLE[(crc xor value) and 0xFF]
    return crc and 0xFFFF
  }
}

private val HEX_DIGITS = "0123456789ABCDEF".toCharArray()

private fun ByteArray.u(index: Int): Int = this[index].toInt() and 0xFF

internal fun hex2(value: Int): String =
  charArrayOf(HEX_DIGITS[(value ushr 4) and 0xF], HEX_DIGITS[value and 0xF]).concatToString()

/** Upper-case hex without `String.format` (this runs for every logged packet). */
fun ByteArray.toHex(separator: String = ""): String {
  if (isEmpty()) return ""
  val sb = StringBuilder(size * (2 + separator.length))
  forEachIndexed { i, byte ->
    if (i > 0) sb.append(separator)
    val v = byte.toInt() and 0xFF
    sb.append(HEX_DIGITS[v ushr 4]).append(HEX_DIGITS[v and 0xF])
  }
  return sb.toString()
}

private fun IntArray.toBytes(): ByteArray = ByteArray(size) { this[it].toByte() }
