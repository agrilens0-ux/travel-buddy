import SwiftUI

struct RootView: View {
    var decoy = false
    var body: some View {
        TabView {
            HomeView().tabItem { Label("Home", systemImage: "house") }
            TranslateHubView().tabItem { Label("Translate", systemImage: "character.bubble") }
            TripView().tabItem { Label("Trip", systemImage: "map") }
            AiHubView().tabItem { Label("AI", systemImage: "sparkles") }
            MoreView(decoy: decoy).tabItem { Label("More", systemImage: "ellipsis") }
        }
        .modifier(TripLinkHandler())     // destinations package: imports a trip opened from a travelbuddy:// link or a shared trip file
    }
}

/// A tab that is not built yet. Says so plainly.
struct Placeholder: View {
    let title: String
    var body: some View {
        NavigationStack {
            ContentUnavailableView("\(title) is not built on iPhone yet", systemImage: "hammer", description: Text("It exists in the Android app and is coming in a later stage."))
                .navigationTitle(title)
        }
    }
}

struct MoreView: View {
    var decoy = false
    var body: some View {
        NavigationStack {
            List {
                Section("Money") {
                    NavigationLink("Expenses") { ExpensesView() }
                    NavigationLink("Currency") { CurrencyView() }
                    NavigationLink("Daily allowance") { AllowanceView() }
                    NavigationLink("Card, ATM or desk?") { PaymentCompareView() }
                }
                Section("Trip") {
                    NavigationLink("Ask for help") { AssistantView() }
                    NavigationLink("Search everything") { SearchView() }
                    NavigationLink("Am I ready?") { ReadinessView() }
                    NavigationLink("Country guide") { CountryGuideView() }
                    NavigationLink("Nearby places and sights") { NearbyView() }
                    NavigationLink("Time") { TimeView() }
                    NavigationLink("Packing") { PackingView() }
                    NavigationLink("Plan") { PlanView() }
                    NavigationLink("Clients and meetings") { ClientsView() }
                    NavigationLink("My travels") { TravelsView() }
                    NavigationLink("Taxi card") { TaxiCardView() }
                    NavigationLink("Trip sheet (PDF)") { TripSheetView() }
                }
                // destinations package
                Section("Destinations and trips") {
                    NavigationLink("Destinations") { DestinationsView() }
                    NavigationLink("Where to go this month") { MonthGuideView() }
                    NavigationLink("My trips") { MyTripsView() }
                    NavigationLink("Pickup name card") { PickupCardView() }
                }
                Section("Safety") {
                    NavigationLink("SOS and check-in") { SosView() }
                    NavigationLink("Medical card") { MedicalCardView() }
                }
                Section("Safe") {
                    NavigationLink("Documents") { DocumentsView() }
                }
                if !decoy {
                    Section("Travelling together") {
                        NavigationLink("My details") { MyDetailsView() }
                        NavigationLink("Group") { GroupListView() }
                    }
                    Section("Backup and security") {
                        NavigationLink("Backup and PIN lock") { SecurityView() }
                        NavigationLink("Privacy and storage") { PrivacyStorageView() }
                    }
                }
            }.navigationTitle("More")
        }
    }
}
