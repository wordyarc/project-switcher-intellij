package dev.ashenarx.project.switcher.intellij.service

import com.intellij.openapi.project.Project
import com.intellij.testFramework.IndexingTestUtil
import com.intellij.testFramework.junit5.fixture.TestFixture
import com.intellij.testFramework.junit5.fixture.projectFixture
import com.intellij.testFramework.junit5.fixture.tempPathFixture
import com.intellij.testFramework.junit5.fixture.testFixture
import java.nio.file.Path

internal fun indexedProjectFixture(
    name: String,
    path: TestFixture<Path> = tempPathFixture(subdirName = name),
): TestFixture<Project> = testFixture {
    val project = projectFixture(path, openAfterCreation = true).init()
    IndexingTestUtil.suspendUntilIndexesAreReady(project)
    initialized(project) {}
}
