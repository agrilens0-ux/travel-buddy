import SwiftUI
import TravelMateCore

struct AiHubView: View {
    @Environment(AiSettingsStore.self) private var settings
    var body: some View {
        NavigationStack {
            List {
                if !settings.enabled { Section { Text("The AI guide is switched off, so nothing is ever sent. Turn it on in AI settings and add your own key.").font(.footnote).foregroundStyle(.orange) } }
                Section("Ask") {
                    NavigationLink("Ask the guide") { AskGuideView(kind: .guide) }
                    NavigationLink("What might they mean?") { InsightView() }
                    NavigationLink("Plan my day") { PlanDayView() }
                }
                // planner package: the Trip Planner page (offline plans, optional AI)
                Section("Plan a trip") { NavigationLink("Trip Planner") { TripPlannerView() } }
                Section { NavigationLink("AI settings, key and limits") { AiSettingsView() } }
                Section { Text("Only text you approve is sent, with card numbers, emails, phone numbers, passport numbers and passwords removed first. It goes straight from this phone to the service you chose, using your own key. We run no server.").font(.footnote).foregroundStyle(.secondary) }
            }.navigationTitle("AI")
        }
    }
}

/// Shows exactly what will be sent (after private details are removed) and asks before sending.
struct AskGuideView: View {
    let kind: AiKind
    @Environment(AiGatewayBox.self) private var box
    @State private var question = ""
    @State private var preview: Scrubber.Result?
    @State private var answer = ""; @State private var cached = false; @State private var problem = ""; @State private var busy = false

    var body: some View {
        Form {
            Section("Your question") { TextEditor(text: $question).frame(minHeight: 90)
                Button("Check what will be sent") { preview = Scrubber.scrub(question); answer = ""; problem = "" }.disabled(question.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty) }
            if let p = preview {
                Section("This is what will be sent") {
                    Text(p.text).font(.callout)
                    if !p.removed.isEmpty { Text("Removed first: " + p.removed.joined(separator: ", ")).font(.footnote).foregroundStyle(.orange) }
                    if let e = box.service.cachedAnswer(.guide, system: Prompts.guideSystem, user: p.text) { Text("You asked this before. The saved answer is free and works offline.").font(.footnote); Button("Show the saved answer") { answer = e.answer; cached = true } }
                    Button(busy ? "Asking…" : "Send") { Task { await send(p.text) } }.disabled(busy || !box.service.settings.enabled)
                    if !box.service.settings.enabled { Text("Turn the AI on in AI settings first.").font(.footnote).foregroundStyle(.secondary) }
                }
            }
            if !problem.isEmpty { Text(problem).foregroundStyle(.red).font(.footnote) }
            if !answer.isEmpty { Section(cached ? "Answer (saved, no tokens used)" : "Answer") { Text(answer).textSelection(.enabled); ShareLink("Share", item: answer)
                Text("Confirm opening hours, prices and rules locally. For anything urgent, call the local emergency number first.").font(.footnote).foregroundStyle(.secondary) } }
        }.navigationTitle("Ask the guide")
    }

    private func send(_ text: String) async {
        busy = true; problem = ""; defer { busy = false }
        do { let r = try await box.service.ask(.guide, system: Prompts.guideSystem, user: text, maxTokens: Prompts.guideMaxTokens, effort: .low); cached = r.cached
            answer = r.refused ? "The service declined to answer that." : r.text }
        catch let e as AiError { problem = e.message } catch { problem = "The request could not be sent." }
    }
}

struct InsightView: View {
    @Environment(AiGatewayBox.self) private var box
    @State private var said = ""; @State private var translated = ""
    @State private var answer = ""; @State private var problem = ""; @State private var busy = false
    var body: some View {
        Form {
            Section("What they said") { TextField("Their words", text: $said); TextField("The translation", text: $translated) }
            Section { Button(busy ? "Asking…" : "What might they mean?") { Task { await go() } }.disabled(busy || said.isEmpty || !box.service.settings.enabled)
                Text("Their words and the translation are sent after private details are removed.").font(.footnote).foregroundStyle(.secondary) }
            if !problem.isEmpty { Text(problem).foregroundStyle(.red).font(.footnote) }
            if !answer.isEmpty { Section("Answer") { Text(answer).textSelection(.enabled) } }
        }.navigationTitle("What might they mean?")
    }
    private func go() async {
        busy = true; problem = ""; defer { busy = false }
        let text = "Original: \(Scrubber.scrub(said).text)\nMachine translation: \(Scrubber.scrub(translated).text)"
        do { let r = try await box.service.ask(.insight, system: Prompts.insightSystem, user: text, maxTokens: Prompts.insightMaxTokens, effort: .low); answer = r.refused ? "The service declined to answer that." : r.text }
        catch let e as AiError { problem = e.message } catch { problem = "The request could not be sent." }
    }
}

struct PlanDayView: View {
    @Environment(AiGatewayBox.self) private var box
    @Environment(PlanStore.self) private var plan
    @State private var place = ""; @State private var date = Date(); @State private var start = "09:00"; @State private var end = "21:00"
    @State private var interests = ""; @State private var budget = ""; @State private var pace = "relaxed"; @State private var group = ""; @State private var busyTimes = ""; @State private var notes = ""
    @State private var result: ParsedPlan?; @State private var problem = ""; @State private var busy = false; @State private var added = false

    var body: some View {
        Form {
            Section("The day") { TextField("Where (city or area)", text: $place); DatePicker("Day", selection: $date, displayedComponents: .date)
                TextField("Starts (09:00)", text: $start); TextField("Ends (21:00)", text: $end); Picker("Pace", selection: $pace) { Text("Relaxed").tag("relaxed"); Text("Balanced").tag("balanced"); Text("Busy").tag("busy") } }
            Section("Details (optional)") { TextField("Interests", text: $interests); TextField("Budget for the day", text: $budget); TextField("Who is travelling", text: $group); TextField("Busy times to avoid (for example lunch 12:00-14:00)", text: $busyTimes); TextField("Other notes", text: $notes) }
            Section { Button(busy ? "Planning…" : "Plan my day") { Task { await go() } }.disabled(busy || !box.service.settings.enabled || !PlanTime.valid(start) || !PlanTime.valid(end))
                Text("The text above is sent after private details are removed.").font(.footnote).foregroundStyle(.secondary) }
            if !problem.isEmpty { Text(problem).foregroundStyle(.red).font(.footnote) }
            if let r = result {
                Section("Your day") { if !r.summary.isEmpty { Text(r.summary).font(.headline) }
                    ForEach(r.stops, id: \.time) { s in VStack(alignment: .leading) { Text("\(s.time)  \(s.title)").font(.headline); if !s.note.isEmpty { Text(s.note).font(.footnote).foregroundStyle(.secondary) } } }
                    ForEach(r.tips, id: \.self) { Text("Tip: \($0)").font(.footnote) }
                    Button(added ? "Added to my plan" : "Add these to my plan") { addAll(r) }.disabled(added) }
            }
        }.navigationTitle("Plan my day")
    }

    private func go() async {
        busy = true; problem = ""; result = nil; added = false; defer { busy = false }
        let f = DateFormatter(); f.locale = Locale(identifier: "en_US_POSIX"); f.dateFormat = "yyyy-MM-dd"
        func s(_ t: String) -> String { Scrubber.scrub(t).text }
        let req = Prompts.PlanRequest(where_: s(place), date: f.string(from: date), start: start, end: end, interests: s(interests), budget: s(budget), pace: pace, group: s(group), busy: s(busyTimes), notes: s(notes))
        do { let r = try await box.service.ask(.plan, system: Prompts.planSystem, user: req.toText(), maxTokens: Prompts.planMaxTokens, effort: .medium)
            if let p = Prompts.parsePlan(r.text) { result = p } else { problem = r.refused ? "The service declined to plan that." : "The plan came back in a form the app could not read. Try again." } }
        catch let e as AiError { problem = e.message } catch { problem = "The request could not be sent." }
    }

    private func addAll(_ r: ParsedPlan) {
        let day = DocumentReminders.localToday(date)
        for s in r.stops { if let ms = PlanTime.toMillis(epochDay: day, time: s.time) { plan.add(title: s.title, timeMillis: ms, notes: s.note, placeName: place.isEmpty ? nil : place) } }
        added = true
    }
}

/// Lets screens reach the one gateway.
@Observable final class AiGatewayBox { let service: AiGatewayService; init(_ s: AiGatewayService) { service = s } }

struct AiSettingsView: View {
    @Environment(AiGatewayBox.self) private var box
    @State private var keyText = ""; @State private var models: [String] = []; @State private var note = ""; @State private var busy = false
    @State private var tick = 0

    var body: some View {
        let s = box.service.settings; let p = s.provider; let _ = tick
        Form {
            Section { Toggle("Use the AI", isOn: Binding(get: { s.enabled }, set: { s.enabled = $0; tick += 1 })); Text("Off by default. Nothing is sent while it is off.").font(.footnote).foregroundStyle(.secondary) }
            Section("Service") {
                Picker("AI service", selection: Binding(get: { s.provider }, set: { s.provider = $0; models = []; note = ""; tick += 1 })) { ForEach(Provider.allCases, id: \.self) { Text($0.label).tag($0) } }
                Text(p.note + " " + p.keyHelp).font(.footnote).foregroundStyle(.secondary)
                if p == .custom { TextField("Web address (https://…)", text: Binding(get: { s.customBase }, set: { s.customBase = $0; tick += 1 })).textInputAutocapitalization(.never).keyboardType(.URL) }
            }
            Section("Your key") {
                if s.hasKey() { Text("Key saved \(s.keyHint())").font(.footnote); Button("Remove key", role: .destructive) { s.clearKey(); tick += 1 } }
                SecureField("Paste your key", text: $keyText).textInputAutocapitalization(.never)
                Button("Save key") {
                    if !p.looksLikeKey(keyText) { note = "That does not look like a \(p.label) key." }
                    else if s.setApiKey(p, keyText) { keyText = ""; note = "Key saved. It is never shown again. Next, check it with the button below."; tick += 1 }
                    else { note = "The iPhone refused to store the key in its Keychain, so it was NOT saved. Nothing was sent anywhere." }
                }.disabled(keyText.isEmpty)
                Text("The key is kept in the iPhone Keychain, never shown again, and never put in a backup.").font(.footnote).foregroundStyle(.secondary)
            }
            Section("Model") {
                Text("Using: \(s.model().isEmpty ? "none chosen" : s.model())").font(.footnote)
                Button(busy ? "Checking…" : "Check key and list models (free)") { Task { await list() } }.disabled(busy || !s.hasKey())
                ForEach(models, id: \.self) { m in Button(m) { s.setModel(p, m); tick += 1 } }
                Button(busy ? "Testing…" : "Send test message (tiny cost)") { Task { await sendTest() } }.disabled(busy || !s.hasKey() || s.model().isEmpty)
                TextField("Or type a model name", text: Binding(get: { s.chosenModel() ?? "" }, set: { s.setModel(p, $0); tick += 1 })).textInputAutocapitalization(.never)
            }
            Section("Limits and cost") {
                Toggle("Economy mode (short answers, cheapest model, saved answers)", isOn: Binding(get: { s.economy }, set: { s.economy = $0; tick += 1 }))
                Picker("Monthly limit", selection: Binding(get: { s.tokenCap }, set: { s.tokenCap = $0; tick += 1 })) { Text("100K tokens").tag(Int64(100_000)); Text("300K tokens").tag(Int64(300_000)); Text("1M tokens").tag(Int64(1_000_000)); Text("3M tokens").tag(Int64(3_000_000)) }
                let u = s.usedTokens()
                Text("This month: \(u.0 + u.1) tokens · \(s.cacheHits()) saved answers reused" + (s.pricesKnown() ? String(format: " · about $%.3f", s.usedUsd()) : "")).font(.footnote)
                Button("Reset this month's count") { s.resetUsage(); tick += 1 }
                Button("Delete saved answers", role: .destructive) { box.service.cache.clear(); note = "Saved answers deleted." }
            }
            if !note.isEmpty { Text(note).font(.footnote) }
        }.navigationTitle("AI settings")
    }

    private func sendTest() async {
        busy = true; note = "Sending a test message…"; defer { busy = false }
        do {
            let r = try await box.service.ask(.test, system: "Say OK.", user: "Reply with the single word OK.", maxTokens: 16, effort: .low)
            note = r.refused ? "The service answered but declined the test." : "It works: \(box.service.settings.provider.label) replied \"\(String(r.text.trimmingCharacters(in: .whitespacesAndNewlines).prefix(40)))\" using \(r.inputTokens + r.outputTokens) tokens (a tiny cost)."
            tick += 1
        } catch let e as AiError { note = e.message } catch { note = "Test failed. Check your internet and the key." }
    }

    private func list() async {
        busy = true; note = ""; defer { busy = false }
        do { models = try await box.service.listModels(); if let pick = ModelPicker.pickCheap(box.service.settings.provider, models), box.service.settings.chosenModel() == nil { box.service.settings.setModel(box.service.settings.provider, pick) }; note = "The key works. \(models.count) models found."; tick += 1 }
        catch let e as AiError { note = e.message } catch { note = "That did not work." }
    }
}
