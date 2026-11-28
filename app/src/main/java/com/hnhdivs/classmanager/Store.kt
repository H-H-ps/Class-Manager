package com.hnhdivs.classmanager

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** تخزين محلي بسيط (SharedPreferences + JSON). لا يحتاج إنترنت إطلاقاً. */
object Store {
    private const val PREFS = "classmanager"
    private const val KEY_STUDENTS = "students"
    private const val KEY_CLASSES = "classes"

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun loadStudents(ctx: Context): List<Student> = try {
        val arr = JSONArray(prefs(ctx).getString(KEY_STUDENTS, "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Student(
                id = o.getString("id"),
                name = o.getString("name"),
                price = o.optLong("price", 0L),
                attended = o.optInt("attended", 0),
                paid = o.optInt("paid", 0),
            )
        }
    } catch (e: Exception) {
        emptyList()
    }

    fun saveStudents(ctx: Context, list: List<Student>) {
        val arr = JSONArray()
        list.forEach { s ->
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("name", s.name)
                    .put("price", s.price)
                    .put("attended", s.attended)
                    .put("paid", s.paid)
            )
        }
        prefs(ctx).edit().putString(KEY_STUDENTS, arr.toString()).apply()
    }

    fun loadClasses(ctx: Context): List<ClassItem> = try {
        val arr = JSONArray(prefs(ctx).getString(KEY_CLASSES, "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val ids = o.getJSONArray("studentIds")
            ClassItem(
                id = o.getString("id"),
                dayId = o.getInt("dayId"),
                minuteOfDay = o.getInt("minuteOfDay"),
                studentIds = (0 until ids.length()).map { ids.getString(it) },
                groupName = o.optString("groupName", ""),
                temporary = o.optBoolean("temporary", false),
                epochDay = o.optLong("epochDay", 0L),
                autoDelete = o.optBoolean("autoDelete", true),
            )
        }
    } catch (e: Exception) {
        emptyList()
    }

    fun saveClasses(ctx: Context, list: List<ClassItem>) {
        val arr = JSONArray()
        list.forEach { c ->
            val ids = JSONArray()
            c.studentIds.forEach { ids.put(it) }
            arr.put(
                JSONObject()
                    .put("id", c.id)
                    .put("dayId", c.dayId)
                    .put("minuteOfDay", c.minuteOfDay)
                    .put("studentIds", ids)
                    .put("groupName", c.groupName)
                    .put("temporary", c.temporary)
                    .put("epochDay", c.epochDay)
                    .put("autoDelete", c.autoDelete)
            )
        }
        prefs(ctx).edit().putString(KEY_CLASSES, arr.toString()).apply()
    }
}
