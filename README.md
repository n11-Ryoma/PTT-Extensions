# PATT Payload Browser — Burp Suite Extension

A Burp Suite extension that brings [PayloadsAllTheThings](https://github.com/swisskyrepo/PayloadsAllTheThings) directly into your workflow.  
Browse, search, and insert 37,000+ vulnerability signatures without leaving Burp.

---

## Features

| Feature | Description |
|---|---|
| **Payload browser** | Tree view organized by vulnerability category, with payload counts |
| **Full-text search** | Instant search across all 37,635 payloads |
| **README viewer** | Each category's vulnerability description shown inline |
| **Insert into Repeater / Interceptor** | Right-click → insert at cursor or replace selection |
| **URL encode option** | Percent-encode before inserting (`%27%20OR%20...`) |
| **Intruder integration** | Use any payload list as an Intruder Extension-generated payload |
| **Persistent settings** | Payload path saved across Burp restarts |

---

## Covered Categories

| Category | Payloads |
|---|---|
| Directory Traversal | 23,058 |
| XSS Injection | 2,639 |
| File Inclusion (LFI) | 7,982 |
| SQL Injection | 1,453 |
| Web Cache Deception | 1,127 |
| Command Injection | 531 |
| Open Redirect | 325 |
| Server Side Template Injection | 105 |
| XXE Injection | 115 |
| Server Side Include Injection | 92 |
| LDAP Injection | 93 |
| NoSQL Injection | 46 |
| Insecure Management Interface | 52 |
| CRLF Injection | 17 |

Only files from `Intruder/` and `Files/` directories are loaded — documentation examples and non-HTTP payloads (GitHub dorks, .NET MachineKeys) are intentionally excluded.

---

## Requirements

- Burp Suite Professional or Community Edition with Montoya API support (2022.9.5+)
- Java 17+
- Maven 3.6+ (build only)
- [PayloadsAllTheThings](https://github.com/swisskyrepo/PayloadsAllTheThings) cloned locally

---

## Installation

### 1. Clone PayloadsAllTheThings

```bash
git clone https://github.com/swisskyrepo/PayloadsAllTheThings.git
```

### 2. Build the extension

```bash
git clone https://github.com/n11-Ryoma/PTT-Extensions.git
cd burp-patt-browser
mvn package
# → target/payload-browser.jar
```

### 3. Load in Burp Suite

1. Open Burp Suite
2. Go to **Extensions → Add**
3. Extension type: **Java**
4. Extension file: `target/payload-browser.jar`
5. Click **Next**

The **PATT** tab will appear in the Burp Suite toolbar.

---

## Usage

### Browsing payloads

Open the **PATT** tab. Select a category in the left tree to load its payloads on the right and display the vulnerability description below.

- **Double-click** a payload → copy to clipboard
- **Search bar** → real-time filter across all categories (up to 500 results shown)
- **⚙ button** → change the PayloadsAllTheThings directory path

### Inserting into Repeater / Interceptor

1. In Repeater or Interceptor, click or select the value you want to replace
2. Right-click → **Insert Payload (PATT)…**
3. Browse or search for a payload, then click **Insert** (or double-click)

Options available in the dialog:
- **URL encode payload (%XX)** — percent-encodes all non-unreserved characters before inserting

The dialog shows the captured insertion point (`Insert at: 342–358 (replaces selection)`) so you can confirm the correct position before inserting.

### Intruder integration

1. In the PATT tab, select a category or file to populate the payload list
2. Click **✓ Set for Intruder** — the status bar confirms the locked list
3. In Burp Intruder, set your injection point markers (`§`)
4. Go to **Payloads** tab → Payload type: **Extension-generated**
5. Payload generator: **PATT Payload Browser**
6. Start the attack

---

## Project Structure

```
src/main/java/burp/
├── PayloadBrowserExtension.java   # Entry point, registers tab / context menu / intruder
├── PayloadStore.java              # Loads and searches payload files
├── PayloadPanel.java              # Main PATT tab UI
├── InsertPayloadDialog.java       # Insert dialog (Repeater / Interceptor)
└── PattPayloadGeneratorProvider.java  # Burp Intruder payload generator
```

---

## Building from source

```bash
mvn package
```

The JAR is produced at `target/payload-browser.jar`. No dependencies are bundled — the Montoya API is provided by Burp at runtime.

---

## License

MIT
# PTT-Extensions
# PTT-Extensions
# PTT-Extensions
# PTT-Extensions
