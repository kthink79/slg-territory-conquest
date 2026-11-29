package com.game.slg.ui

import android.content.Context
import android.content.SharedPreferences
import com.game.slg.core.save.CampaignPrefs
import com.game.slg.core.save.CampaignSave
import com.game.slg.core.save.CampaignStore
import com.game.slg.core.save.PrefReader
import com.game.slg.core.save.PrefWriter

/**
 * SharedPreferences 기반 진행 저장소.
 * 인트로 시청 여부와 재개용 캠페인 최소값을 보관한다.
 *
 * v0.12.0(2026-11-29): 직렬화는 [CampaignPrefs] 코덱으로 옮기고 이 클래스는 어댑터만 한다.
 * `load()`·`save()` 에 빠져 있던 네 필드(절기 주기·자동 진행·AI 대행·마지막 시계 시각)가
 * 코덱에 함께 들어가, 앱을 다시 열어도 설정과 미접속 경과가 유지된다.
 */
class AndroidCampaignStore(context: Context) : CampaignStore {

    private val prefs = context.applicationContext
        .getSharedPreferences("slg_campaign", Context.MODE_PRIVATE)

    private val reader = object : PrefReader {
        override fun string(key: String): String? = prefs.getString(key, null)
        override fun int(key: String, fallback: Int): Int = prefs.getInt(key, fallback)
        override fun long(key: String, fallback: Long): Long = prefs.getLong(key, fallback)
        override fun bool(key: String, fallback: Boolean): Boolean = prefs.getBoolean(key, fallback)
        override fun stringSet(key: String): Set<String>? = prefs.getStringSet(key, null)
    }

    override fun isIntroSeen(): Boolean = prefs.getBoolean(CampaignPrefs.KEY_INTRO_SEEN, false)

    override fun setIntroSeen(seen: Boolean) {
        prefs.edit().putBoolean(CampaignPrefs.KEY_INTRO_SEEN, seen).apply()
    }

    override fun load(): CampaignSave? = CampaignPrefs.load(reader)

    override fun save(save: CampaignSave?) {
        if (save == null) {
            // 새 게임 — 저장을 비우고 인트로 시청 표시만 남긴다
            prefs.edit().clear().putBoolean(CampaignPrefs.KEY_INTRO_SEEN, true).apply()
            return
        }
        val editor = prefs.edit()
        CampaignPrefs.save(PrefWriterAdapter(editor), save)
    }

    /** SharedPreferences.Editor → [PrefWriter] 어댑터 */
    private class PrefWriterAdapter(
        private val editor: SharedPreferences.Editor
    ) : PrefWriter {
        override fun putString(key: String, value: String?): PrefWriter = also {
            editor.putString(key, value)
        }

        override fun putInt(key: String, value: Int): PrefWriter = also {
            editor.putInt(key, value)
        }

        override fun putLong(key: String, value: Long): PrefWriter = also {
            editor.putLong(key, value)
        }

        override fun putBool(key: String, value: Boolean): PrefWriter = also {
            editor.putBoolean(key, value)
        }

        override fun putStringSet(key: String, value: Set<String>): PrefWriter = also {
            editor.putStringSet(key, value)
        }

        override fun apply() {
            editor.apply()
        }
    }
}
