package com.crystallistings.app

import java.util.Base64

/** A real picture to use as a receipt: a white 8×16 PNG, small enough to keep here as text. */
val receiptPng: ByteArray =
    Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAgAAAAQCAIAAACk6KkqAAAAEUlEQVR42mP4jwMwjEoMhAQA5wZ+kEub/+YAAAAASUVORK5CYII=")
