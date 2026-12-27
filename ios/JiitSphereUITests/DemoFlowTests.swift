import XCTest

final class DemoFlowTests: XCTestCase {
    func testDemoSignInBrowsePortalAndSignOut() {
        let app = XCUIApplication()
        app.launchArguments = ["-resetSession"]
        app.launch()

        XCTAssertTrue(app.tabBars.buttons["Study Material"].waitForExistence(timeout: 90))
        XCTAssertTrue(app.staticTexts.matching(NSPredicate(format: "label CONTAINS[c] 'Sem'")).firstMatch.waitForExistence(timeout: 90))

        sleep(2)
        shot(app, "01-study-material")
        app.tabBars.buttons["Portal"].tap()
        let demo = app.buttons["try-demo"]
        XCTAssertTrue(demo.waitForExistence(timeout: 10))
        shot(app, "02-login")
        demo.tap()

        XCTAssertTrue(app.buttons["chip-Attendance"].waitForExistence(timeout: 90))
        XCTAssertTrue(app.staticTexts["Demo"].exists)
        sleep(3)
        shot(app, "03-attendance")
        for chip in ["Grades", "Exams", "Subjects", "Fees", "Profile"] {
            let button = app.buttons["chip-\(chip)"]
            var tries = 0
            while !button.isHittable && tries < 4 { app.scrollViews.firstMatch.swipeLeft(); tries += 1 }
            button.tap()
            XCTAssertTrue(app.navigationBars[chip].waitForExistence(timeout: 10), chip)
            sleep(3)
            shot(app, "04-\(chip.lowercased())")
        }
        XCTAssertTrue(app.staticTexts["Dhirender Choudhary"].waitForExistence(timeout: 60))

        app.buttons["sign-out"].tap()
        XCTAssertTrue(app.buttons["try-demo"].waitForExistence(timeout: 10))
    }

    private func shot(_ app: XCUIApplication, _ name: String) {
        let a = XCTAttachment(screenshot: app.screenshot())
        a.name = name
        a.lifetime = .keepAlways
        add(a)
    }
}
