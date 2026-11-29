package com.acpdk.obdnex.core

val CAR_MAKES = listOf(
    "Abarth", "Acura", "Aiways", "Alfa Romeo", "Alpine", "Aston Martin", "Audi", "Bentley", "BMW", "Buick", "BYD", "Cadillac",
    "Chery", "Chevrolet", "Chrysler", "Citroën", "Cupra", "Dacia", "Daewoo", "Daihatsu", "Datsun", "Dodge", "DS", "Ferrari",
    "Fiat", "Ford", "Geely", "Genesis", "GMC", "Great Wall", "Haval", "Holden", "Honda", "Hummer", "Hyundai", "Infiniti",
    "Isuzu", "Iveco", "Jaguar", "Jeep", "KGM", "Kia", "Lada", "Lamborghini", "Lancia", "Land Rover", "Leapmotor", "Lexus",
    "Lincoln", "Lotus", "Lynk & Co", "Mahindra", "Maserati", "Maruti Suzuki", "Mazda", "McLaren", "Mercedes-Benz", "Mercury",
    "MG", "Mini", "Mitsubishi", "Nissan", "Oldsmobile", "Omoda", "Opel", "Perodua", "Peugeot", "Plymouth", "Polestar",
    "Pontiac", "Porsche", "Proton", "Ram", "Renault", "Rolls-Royce", "Rover", "Saab", "Saturn", "Scion", "Seat", "Škoda",
    "Smart", "SsangYong", "Subaru", "Suzuki", "Tata", "Tesla", "Toyota", "Vauxhall", "Volkswagen", "Volvo", "Xpeng",
)

const val FIRST_OBD_YEAR = 1990

fun carMake(text: String): String? {
    val words = plain(text)
    return CAR_MAKES.filter { plain(it).let { make -> words.startsWith(make) || " $make" in words } }
        .minWithOrNull(compareBy<String> { words.indexOf(plain(it)) }.thenByDescending { it.length })
}

fun models(keys: List<String>, make: String): List<String> {
    val brand = plain(make).replace(' ', '-') + "-"
    return keys.filter { plain(it).startsWith(brand) }.map { key -> name(key.drop(brand.length)) }.sorted()
}

fun plain(text: String) = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD).replace(MARKS, "").lowercase()

private val MARKS = Regex("\\p{M}")

private fun name(key: String) = key.split('-').reduce { text, part -> text + (if (text.substringAfterLast(' ').length == 1) "-" else " ") + part }

fun closest(models: List<String>, text: String?): String? {
    val wanted = plain(text ?: return null).filter(Char::isLetterOrDigit)
    return models.filter { wanted.startsWith(plain(it).filter(Char::isLetterOrDigit)) }.maxByOrNull { it.length }
}
