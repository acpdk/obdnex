package com.acpdk.obdnex.core

class FakeAdapter(private val replies: Map<String, String>) : ObdTransport {

    private var headers = false

    override suspend fun open() = Unit

    override suspend fun send(command: String): String {
        if (command == "ATH1" || command == "ATH0") headers = command == "ATH1"
        return replies[if (headers) "H$command" else command] ?: if (command.startsWith("AT")) "OK" else "NO DATA"
    }

    override fun close() = Unit
}

val CAN_CAR = mapOf(
    "ATWS" to "ELM327 v1.5",
    "STI" to "?",
    "ATDPN" to "A6",
    "ATDP" to "AUTO, ISO 15765-4 (CAN 11/500)",
    "ATRV" to "12.4V",
    "0100" to "4100BE3FA813",
    "H0100" to "7E8064100BE3FA813",
    "0101" to "410181076504",
    "H03" to "7E80443010301",
    "0151" to "415101",
    "0902" to "014\n0:490201575657\n1:5A5A5A314B5A41\n2:4D363930313131",
    "020200" to "4202000301",
    "020500" to "4205007B",
    "020C00" to "42050C1AF8",
    "04" to "44",
    "H04" to "7E80144",
    "01050C" to "41057B0C1AF8",
    "010C05" to "410C1AF8057B",
    "0600" to "460040000001",
    "0620" to "462000000001",
    "0640" to "464000000001",
    "0660" to "466000000001",
    "0680" to "468000000001",
    "06A0" to "46A040000000",
    "06A2" to "46A20C240005000000FF",
    "0602" to "4602010A0FA008001F40",
    "H3E00" to "7E8027E00",
    "H19020D" to "7E8075902FF04200D08",
)
