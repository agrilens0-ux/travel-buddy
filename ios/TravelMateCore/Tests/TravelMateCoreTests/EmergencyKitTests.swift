import XCTest
@testable import TravelMateCore

/// Mirrors the Android EmergencyKitTest for the Swift port.
final class EmergencyKitTests: XCTestCase {
    let src = KitSource(name: "Asha Rao", blood: "O+", allergies: "penicillin", conditions: "asthma", medicines: "inhaler",
                        contacts: [("Ravi", "+91 98765 43210")], language: "English, Hindi", hotel: "Hotel Sunrise, 12 Main St")

    func testOffByDefaultAndSensibleDefaultFields() {
        let s = KitStore(MemoryKeyValue())
        XCTAssertFalse(s.cardOn); XCTAssertFalse(s.rememberFix)
        XCTAssertEqual(s.visible, EmergencyKit.defaultVisible)
        XCTAssertFalse(s.visible.contains(.conditions)); XCTAssertFalse(s.visible.contains(.hotel))
    }

    func testOnlyTickedFieldsAreVisible() {
        let lines = EmergencyKit.visibleLines(src, [.name, .allergies])
        XCTAssertEqual(lines, [EmergencyKit.Line(label: "Name", value: "Asha Rao"), EmergencyKit.Line(label: "Allergies", value: "penicillin")])
        let text = lines.map { $0.value }.joined(separator: ", ")
        XCTAssertFalse(text.contains("asthma")); XCTAssertFalse(text.contains("Sunrise")); XCTAssertFalse(text.contains("98765"))
        XCTAssertTrue(EmergencyKit.visibleLines(src, []).isEmpty)
    }

    func testEmptyValuesAreSkippedAndContactsListed() {
        let lines = EmergencyKit.visibleLines(KitSource(name: "  ", contacts: [("Ravi", "123"), ("X", "")]), Set(KitField.allCases))
        XCTAssertEqual(lines, [EmergencyKit.Line(label: "Emergency contacts", value: "Ravi: 123")])
    }

    func testFieldsRoundTripAndNilMeansDefault() {
        let set: Set<KitField> = [.blood, .hotel]
        XCTAssertEqual(EmergencyKit.decodeFields(EmergencyKit.encodeFields(set)), set)
        XCTAssertEqual(EmergencyKit.decodeFields(""), [])
        XCTAssertEqual(EmergencyKit.decodeFields(nil), EmergencyKit.defaultVisible)
    }

    func testCardCopyIsOnlyWhatWasSavedAndClearsOnOff() {
        let s = KitStore(MemoryKeyValue())
        s.saveCard(EmergencyKit.visibleLines(src, [.blood]))
        XCTAssertEqual(s.card(), [EmergencyKit.Line(label: "Blood group", value: "O+")])
        s.clearCard(); XCTAssertTrue(s.card().isEmpty)
    }

    func testLocationMessageHasLinkCoordsTimeAndHotel() {
        let now: Int64 = 10_000_000
        let p = EmergencyKit.Place(lat: 48.85837, lon: 2.29448, accuracyM: 12, timeMillis: now - 2 * 3_600_000)
        let m = EmergencyKit.locationMessage(p, nowMillis: now, timeText: "14:05", name: "Asha Rao", hotel: "Hotel Sunrise")
        XCTAssertTrue(m.contains("https://maps.google.com/?q=48.85837,2.29448"), m)
        XCTAssertTrue(m.contains("48.85837, 2.29448")); XCTAssertTrue(m.contains("14:05")); XCTAssertTrue(m.contains("2 h ago"))
        XCTAssertTrue(m.contains("Asha Rao")); XCTAssertTrue(m.contains("Hotel Sunrise")); XCTAssertTrue(m.contains("last known place"))
        let fresh = EmergencyKit.locationMessage(EmergencyKit.Place(lat: p.lat, lon: p.lon, accuracyM: 12, timeMillis: now - 30_000), nowMillis: now, timeText: "16:00")
        XCTAssertFalse(fresh.contains("last known"))
        XCTAssertTrue(EmergencyKit.noPositionMessage(name: "A").contains("could not find"))
    }

    func testAgeText() {
        XCTAssertEqual(EmergencyKit.ageText(30_000), "just now"); XCTAssertEqual(EmergencyKit.ageText(5 * 60_000), "5 min ago")
        XCTAssertEqual(EmergencyKit.ageText(2 * 3_600_000), "2 h ago"); XCTAssertEqual(EmergencyKit.ageText(3 * 86_400_000), "3 days ago")
        XCTAssertEqual(EmergencyKit.ageText(-5), "just now")
    }

    func testLastFixOnlyKeptWhenOnAndOnlyNewest() {
        let s = KitStore(MemoryKeyValue())
        let a = EmergencyKit.Place(lat: 1, lon: 2, accuracyM: nil, timeMillis: 100), b = EmergencyKit.Place(lat: 3, lon: 4, accuracyM: 5, timeMillis: 200)
        XCTAssertFalse(s.saveFix(a)); XCTAssertNil(s.lastFix())
        s.rememberFix = true
        XCTAssertTrue(s.saveFix(a)); XCTAssertTrue(s.saveFix(b)); XCTAssertFalse(s.saveFix(a))
        XCTAssertEqual(s.lastFix(), b)
        s.rememberFix = false; XCTAssertNil(s.lastFix())
    }

    func testDecoyStoreNeverSharesRealData() {
        let real = KitStore(MemoryKeyValue()); real.cardOn = true; real.saveCard([EmergencyKit.Line(label: "Name", value: "Real")]); real.language = "Hindi"
        let decoy = KitStore(MemoryKeyValue())
        XCTAssertFalse(decoy.cardOn); XCTAssertTrue(decoy.card().isEmpty); XCTAssertEqual(decoy.language, "")
    }

    func testPhrasesTranslateUsersOwnAllergiesAndNumber() {
        let p = EmergencyKit.phrases(allergies: "peanuts", phone: "+91 123")
        XCTAssertEqual(p.map { $0.english }, ["I need a doctor.", "Please call the police.", "I am allergic to peanuts.", "I am lost.", "Please call this number.", "Where is the hospital?", "Where is the pharmacy?", "Where is the embassy?"])
        XCTAssertEqual(p.first { $0.english.hasPrefix("Please call this") }?.extra, "+91 123")
        XCTAssertFalse(EmergencyKit.phrases(allergies: "", phone: "").contains { $0.english.contains("allergic") })
    }

    func testEverySituationHasShortNumberedStepsForAnyContext() {
        XCTAssertEqual(EmergencyKit.situations.count, 7)
        let ctxs = [EmergencyKit.Context(),
                    EmergencyKit.Context(countryName: "France", numbers: EmergencyData.forCountry("fr"), insurer: "Acme", insurancePhone: "+1 555", hasPolicy: true, cardNotes: ["My bank card"], hotel: "Hotel X", mission: IndiaMissions.forCountry("fr"))]
        for c in ctxs { for s in EmergencyKit.situations {
            let steps = EmergencyKit.steps(s.key, c)
            XCTAssertTrue((4...6).contains(steps.count), "\(s.key) has \(steps.count)")
            XCTAssertTrue(steps.allSatisfy { !$0.trimmingCharacters(in: .whitespaces).isEmpty && !$0.contains("null") && !$0.contains("{") })
        } }
    }

    func testStepsUseTripDetailsAndNeverInventAnEmbassy() {
        let fr = EmergencyKit.Context(countryName: "France", numbers: EmergencyData.forCountry("fr"), insurer: "Acme", insurancePhone: "+1 555", hasPolicy: true, mission: IndiaMissions.forCountry("fr"))
        XCTAssertTrue(EmergencyKit.steps("medical", fr).contains { $0.contains("Acme") && $0.contains("+1 555") })
        XCTAssertTrue(EmergencyKit.steps("passport", fr).contains { $0.contains("17") })
        let none = EmergencyKit.Context(countryName: "Fiji", mission: IndiaMissions.forCountry("xx"))
        XCTAssertTrue(EmergencyKit.steps("passport", none).contains { $0.contains("official travel advice") })
        XCTAssertTrue(EmergencyKit.steps("medical", EmergencyKit.Context()).contains { $0.contains("insurance") })
    }

    func testCardBlockDocsAreFoundByTitle() {
        XCTAssertTrue(EmergencyKit.isCardBlockDoc(type: "Other", title: "Bank card block number"))
        XCTAssertFalse(EmergencyKit.isCardBlockDoc(type: "Loyalty card", title: "Air miles card"))
        XCTAssertFalse(EmergencyKit.isCardBlockDoc(type: "Passport", title: "Passport"))
    }

    func testMissionsAreCompleteAndSourced() {
        let all = IndiaMissions.all
        XCTAssertEqual(all.count, Set(all.map { $0.iso }).count)
        for m in all {
            XCTAssertTrue(m.iso.count == 2 && m.iso == m.iso.lowercased(), m.iso)
            XCTAssertTrue(!m.address.isEmpty && !m.phone.isEmpty && !m.phoneNote.isEmpty, m.iso)
            XCTAssertTrue(m.url.hasPrefix("https://") && m.url.contains(".gov.in"), m.iso)
            XCTAssertFalse([m.address, m.phone].contains { $0.uppercased().contains("UNVERIFIED") }, m.iso)
        }
        XCTAssertNotNil(IndiaMissions.forCountry("FR")); XCTAssertNil(IndiaMissions.forCountry("sg")); XCTAssertNil(IndiaMissions.forCountry(nil))
    }

    func testReadyCheckListsWhatIsMissing() {
        XCTAssertEqual(EmergencyKit.kitMissing(medicalFilled: false, contacts: 0, hasInsurance: false), ["medical card", "an emergency contact", "insurance"])
        XCTAssertTrue(EmergencyKit.kitMissing(medicalFilled: true, contacts: 1, hasInsurance: true).isEmpty)
    }
}
