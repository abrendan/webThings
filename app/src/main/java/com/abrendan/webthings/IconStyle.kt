package com.abrendan.webthings

internal enum class Motif(val aliases: String) {
    PHONE("dialer phone telefon"), PEOPLE("contacts kontakte addressbook"),
    MAIL("email mail gmail outlook"), DATE("calendar kalender"),
    CAMERA("camera kamera"), PHOTOS("gallery gallery3d photos galerie"),
    MUSIC("music musik musicplayer"), CHAT("messages messaging mms sms nachrichten"),
    SETTINGS("settings einstellungen"), CLOCK("clock alarmclock deskclock uhr"),
    FILES("files filesgo documentsui myfiles dateien"), CALC("calculator calculator2 rechner"),
    BROWSER("browser chrome firefox internet sbrowser"), NOTES("notes memo notizen keep"),
    VIDEO("video videos videoplayer"), MAP("maps navigation karten"), FRAME("");

    companion object {
        private val lookup = entries.filterNot { it == FRAME }.flatMap { motif ->
            motif.aliases.split(' ').map { it to motif }
        }.toMap()
        fun select(enabled: Boolean, pkg: String, label: String, slot: Int? = null): Motif? {
            if (!enabled) return null
            if (slot != null) return listOf(PHONE, PEOPLE, MAIL, DATE)[slot]
            return lookup[label.trim().lowercase()] ?: lookup[pkg.substringAfterLast('.').lowercase()] ?: FRAME
        }
    }
}
