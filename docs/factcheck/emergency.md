# Fact-check record: Emergency kit, Indian missions abroad

Checked on **2026-12-06**. Used by `logic/EmergencyKit.kt` (`IndiaMissions`) and shown in Emergency kit > If something is lost > Embassy or consulate.

Rule: an entry exists only when the address and phone were read on the mission's own official page (a `.gov.in` site of that embassy or high commission). Nothing is filled in from memory. The MEA directory page (mea.gov.in/indian-missions-abroad-new.htm) returned "page not found" on the check day, so it was not used. A country without an entry shows "I do not have a checked address for this country. Check your government's official travel advice site." plus the link https://www.mea.gov.in, and a template for other nationalities.

Phone shown = the number the mission itself labels as emergency (most missions say it is for Indian nationals in distress, often after hours; only some say 24x7) or, where no emergency number was read, its main line. The screen shows that label next to the number. Numbers and addresses change: the screen tells the user to check the page.

## Entries in the app (page read)
| Country | Mission | Page read |
|---|---|---|
| Thailand | Embassy, Bangkok | https://embassyofindiabangkok.gov.in/eoibk_pages/OTM |
| Vietnam | Embassy, Hanoi | https://www.indembassyhanoi.gov.in/page/contact-us/ |
| Japan | Embassy, Tokyo (24x7 line, block marked "as on 16.10.2024") | https://www.indembassy-tokyo.gov.in/ |
| Malaysia | High Commission, Kuala Lumpur (WhatsApp only) | https://www.hcikl.gov.in/ |
| Philippines | Embassy, Manila (chancery line; the page lists two different emergency numbers and does not say which is current, so neither is shown) | https://www.eoimanila.gov.in/contact-us |
| Hong Kong | Consulate General | https://cgihk.gov.in/ |
| South Korea | Embassy, Seoul (only number on the page) | https://www.indembassyseoul.gov.in/ |
| Nepal | Embassy, Kathmandu | https://www.indembkathmandu.gov.in/contacts |
| Cambodia | Embassy, Phnom Penh | https://www.embindpp.gov.in/ |
| UAE | Embassy, Abu Dhabi (toll-free hotline, inside the UAE) | https://www.indembassyuae.gov.in/page/hotlines-24x7/ (+ contact-us2) |
| Oman | Embassy, Muscat | https://www.indemb-oman.gov.in/page/emergency-contacts/ |
| Jordan | Embassy, Amman | https://indembassy-amman.gov.in/Contactus.html |
| Egypt | Embassy, Cairo (main line, no emergency line on page) | https://www.eoicairo.gov.in/page/contact-us/ |
| Turkiye | Embassy, Ankara (home page; contact page gave 404) | https://www.indembassyankara.gov.in/ |
| Kenya | High Commission, Nairobi | https://www.hcinairobi.gov.in/eoinrb_pages/MjY4 |
| South Africa | High Commission, Pretoria (24/7) | https://www.hcipretoria.gov.in/page/emergency-cases-and-contacts/ |
| Namibia | High Commission, Windhoek (main line) | https://www.hciwindhoek.gov.in/contact.php |
| Seychelles | High Commission, Victoria | https://www.hciseychelles.gov.in/page/contact-us/ |
| Australia | High Commission, Canberra (new address 15 Tench Street; emergency number not read on a page, so main line shown) | https://www.hcicanberra.gov.in/page/contact-us/ |
| New Zealand | High Commission, Wellington (death and medical emergencies only) | https://www.hciwellington.gov.in/page/contact/ |
| Fiji | High Commission, Suva | https://www.indiainfiji.gov.in/page/contact-us/ |
| UK | High Commission, London | https://www.hcilondon.gov.in/page/contact-us-sub/ |
| Ireland | Embassy, Dublin (main line, email preferred) | https://www.indianembassydublin.gov.in/page/contact-us/ |
| France (and Monaco) | Embassy, Paris, chancery address only (consular section's street line was not captured) | https://www.eoiparis.gov.in/page/contact-details |
| Italy | Embassy, Rome | https://www.indianembassyrome.gov.in/page/contact-number-for-emergencies/ |
| Spain | Embassy, Madrid | https://www.eoimadrid.gov.in/contact-us.php |
| Portugal | Embassy, Lisbon | https://eoilisbon.gov.in/pages/ODI |
| Austria | Embassy, Vienna (main reception) | https://www.eoivienna.gov.in/pages/MjY |
| Switzerland | Embassy, Berne | https://www.indembassybern.gov.in/page/contact-us/ |
| Netherlands | Embassy, The Hague | https://www.indianembassynetherlands.gov.in/page/contact-us/ |
| Belgium | Embassy, Brussels | https://www.indianembassybrussels.gov.in/contacts.php |
| Sweden | Embassy, Stockholm (visiting address) | https://www.indembassysweden.gov.in/page/contact-us/ |
| Norway | Embassy, Oslo | https://www.indianembassyoslo.gov.in/page/contact-us/ |
| Denmark | Embassy, Copenhagen (home page) | https://www.indianembassycopenhagen.gov.in/ |
| Iceland | Embassy, Reykjavik (home page) | https://indianembassyreykjavik.gov.in/ |
| Poland | Embassy, Warsaw | https://www.indianembassywarsaw.gov.in/page/contact-us/ |
| Czech Republic | Embassy, Prague (postal address) | https://www.eoiprague.gov.in/page/contact/ |
| Hungary | Embassy, Budapest | https://www.eoibudapest.gov.in/page/contact-us/ |
| Croatia | Embassy, Zagreb | https://www.indianembassyzagreb.gov.in/page/contact-us/ |
| Greece | Embassy, Athens (24x7 call service) | https://www.indiaingreece.gov.in/page/emergency-cases-and-contacts/ |
| USA | Embassy, Washington DC, chancery (no emergency number on the page; main line shown) | https://www.indianembassyusa.gov.in/ |
| Canada | High Commission, Ottawa (emergencies and death cases only) | https://www.hciottawa.gov.in/ |
| Mexico | Embassy, Mexico City (24/7, Indian nationals) | https://www.indiainmexico.gov.in/eoimx_pages/MTE1 |
| Brazil | Embassy, Brasilia (24x7, Indians living in Brazil) | https://www.eoibrasilia.gov.in/ |
| Argentina | Embassy, Buenos Aires | https://www.indembarg.gov.in/ |
| Chile | Embassy, Santiago (24x7, Indians only) | https://www.indianembassysantiago.gov.in/ |
| Peru | Embassy, Lima | https://eoilima.gov.in/page/contact-us/ |
| Colombia | Embassy, Bogota (also serves Ecuador) | https://www.eoibogota.gov.in/page/contact-details/ |

## Not included (could not be read on an official page on 2026-12-06): shows the "check official travel advice" text
- Indonesia, Singapore, Taiwan (India Taipei Association), Sri Lanka, Maldives: the mission sites returned 403, timed out or did not resolve.
- China: phone lines were read but the street address was not (only "Chaoyang, 100125").
- Bhutan: only a PO box line was read.
- Germany: the mission site refused connections; the address appeared only in the igod.gov.in directory (government listing, not the mission's page), so it was left out.
- Morocco, Tanzania, Zambia, Mauritius: the mission pages could only be seen as search excerpts (403 or certificate error), so left out.
- Ecuador (Bogota covers it; the Quito address and phone were not found on an official page), Costa Rica (covered from Panama; the honorary consulate was not verified), French Polynesia and Monaco (Monaco is covered by the Paris embassy per its page header; French Polynesia: no official statement found).

## What is NOT claimed
- No embassy data for travellers of other nationalities: the app shows a template ("search your own government's official travel advice") instead.
- The emergency numbers (police, ambulance) are the app's existing list (EmergencyData, cross-checked 2026-11-25).
- The phone-lost and wallet steps are general advice, not a country rule. Steps never state a legal rule.
