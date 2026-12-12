package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.input

object HoldGesturePolicy {
    fun shouldCancel(insideTarget: Boolean, consumedByScroll: Boolean): Boolean =
        !insideTarget || consumedByScroll
}
