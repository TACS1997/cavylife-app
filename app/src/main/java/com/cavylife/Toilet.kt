package com.cavylife

/** A pee (poop = false) or poop log entry. The bathroom module was removed (1.82); old entries are only kept so backups keep them. */
data class Toilet(val id: Long, val at: Long, val poop: Boolean, val v: Int = 0)
