package org.json
class JSONArray { fun length(): Int = 0; fun getJSONArray(i: Int): JSONArray = this; fun getDouble(i: Int): Double = 0.0; fun getJSONObject(i: Int): JSONObject = JSONObject("") }
class JSONObject(s: String) {
    fun getJSONArray(k: String): JSONArray = JSONArray(); fun getJSONObject(k: String): JSONObject = this
    fun getString(k: String): String = ""; fun optJSONArray(k: String): JSONArray? = null
    fun optJSONObject(k: String): JSONObject? = null; fun optString(k: String): String = ""; fun getDouble(k: String): Double = 0.0
}
