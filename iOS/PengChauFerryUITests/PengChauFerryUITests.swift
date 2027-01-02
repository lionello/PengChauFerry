//
//  PengChauFerryUITests.swift
//  PengChauFerryUITests
//
//  Created by Lionello Lunesu on 8/3/2020.
//  Copyright © 2020 Lionello Lunesu. All rights reserved.
//

import XCTest

class PengChauFerryUITests: XCTestCase {

    override func setUp() {
        // Put setup code here. This method is called before the invocation of each test method in the class.

        // In UI tests it is usually best to stop immediately when a failure occurs.
        continueAfterFailure = false

        // In UI tests it’s important to set the initial state - such as interface orientation - required for your tests before they run. The setUp method is a good place to do this.
    }

    override func tearDown() {
        // Put teardown code here. This method is called after the invocation of each test method in the class.
    }

    func testDeparturePicker() {
        let app = XCUIApplication()
        app.launch()
        let system = XCUIApplication(bundleIdentifier: "com.apple.springboard")
        let locationAlert = system.alerts.firstMatch
        if locationAlert.waitForExistence(timeout: 3) {
            let deny = locationAlert.buttons["Don’t Allow"]
            if deny.exists { deny.tap() }
        }

        let departure = app.buttons["departure-pier"]
        XCTAssertTrue(departure.waitForExistence(timeout: 5))
        departure.tap()
        XCTAssertTrue(app.pickerWheels.firstMatch.waitForExistence(timeout: 5))

        let screenshot = XCTAttachment(screenshot: app.screenshot())
        screenshot.name = "Peng Chau departure piers"
        screenshot.lifetime = .keepAlways
        add(screenshot)
    }

    func testLaunchPerformance() {
        if #available(macOS 10.15, iOS 13.0, tvOS 13.0, *) {
            // This measures how long it takes to launch your application.
            measure(metrics: [XCTOSSignpostMetric.applicationLaunch]) {
                XCUIApplication().launch()
            }
        }
    }
}
