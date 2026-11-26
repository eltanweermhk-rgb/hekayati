package com.hekayati.app.pipeline

import android.graphics.Bitmap

/**
 * In-memory hand-off between the capture → enhance → cutout screens.
 * Phase 1 keeps it simple; if the system kills the app mid-flow the child
 * just takes the photo again.
 */
class PipelineSession {
    var projectId: Long = -1
    var source: Bitmap? = null
    var enhanced: Bitmap? = null

    fun start(projectId: Long, source: Bitmap) {
        clear()
        this.projectId = projectId
        this.source = source
    }

    fun clear() {
        projectId = -1
        source = null
        enhanced = null
    }
}
