package com.kaisen.jarvis

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkspacePathTest {
    @Test
    fun acceptsSafeNestedPaths() {
        assertTrue(WorkspacePath.isSafeRelativePath("Main.kt"))
        assertTrue(WorkspacePath.isSafeRelativePath("app/src/Main.kt"))
        assertTrue(WorkspacePath.isSafeRelativePath("assets/icons/logo.xml"))
    }

    @Test
    fun rejectsTraversalAndAbsolutePaths() {
        assertFalse(WorkspacePath.isSafeRelativePath("../secret.txt"))
        assertFalse(WorkspacePath.isSafeRelativePath("app/../../secret.txt"))
        assertFalse(WorkspacePath.isSafeRelativePath("/storage/secret.txt"))
        assertFalse(WorkspacePath.isSafeRelativePath("C:/secret.txt"))
        assertFalse(WorkspacePath.isSafeRelativePath("app\\secret.txt"))
    }

    @Test
    fun rejectsEmptySegmentsAndControlCharacters() {
        assertFalse(WorkspacePath.isSafeRelativePath(""))
        assertFalse(WorkspacePath.isSafeRelativePath("app//Main.kt"))
        assertFalse(WorkspacePath.isSafeRelativePath("app/"))
        assertFalse(WorkspacePath.isSafeRelativePath("app/\nMain.kt"))
    }
}
