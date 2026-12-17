package org.dhis2.mobile.commons.providers

const val SECURE_CREDENTIALS = "SECURE_CREDENTIALS"
const val SECURE_SERVER_URL = "SEURE_SERVER_URL"
const val SECURE_USER_NAME = "SECURE_USER_NAME"
const val SECURE_PASS = "SECURE_PASS"

/** The saved login. The login offers to enable biometrics only when none of these is stored. */
val SAVED_LOGIN_KEYS = listOf(SECURE_CREDENTIALS, SECURE_SERVER_URL, SECURE_USER_NAME)
const val SHARE_PREFS = "org.dhis2"
const val LAST_META_SYNC = "last_meta_sync"
const val TIME_META = "timeMeta"
const val LAST_META_SYNC_STATUS = "last_meta_sync_status"
const val LAST_DATA_SYNC = "last_data_sync"
const val TIME_DATA = "timeData"
const val LAST_DATA_SYNC_STATUS = "last_data_sync_status"
const val SYNC_RESULT = "sync_result"
const val BIOMETRIC_CREDENTIALS = "biometric_credentials"
const val EVENT_MAX = "EVENT_MAX"
const val EVENT_MAX_DEFAULT = 1000
const val TEI_MAX = "TEI_MAX"
const val TEI_MAX_DEFAULT = 500
const val LIMIT_BY_ORG_UNIT = "LIMIT_BY_ORG_UNIT"
const val LIMIT_BY_PROGRAM = "LIMIT_BY_PROGRAM"
const val MAX_RESERVED_VALUES = 100
