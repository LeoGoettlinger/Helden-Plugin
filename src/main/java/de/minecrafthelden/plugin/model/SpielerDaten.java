package de.minecrafthelden.plugin.model;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class SpielerDaten {

    private UUID uuid;
    private String name;
    private int herzen;
    private int maxHerzen;
    private boolean aufLinkedHeart;
    private boolean ausgeschieden;
    private String linkedHeartPartner;
    private int duelAnzahl;

    /** Unix-Timestamp (ms), wann der Bann abläuft. -1 = permanenter Bann, 0 = kein Bann. */
    private long bannBis = 0L;

    // ── Stats ────────────────────────────────────────────────────────────────

    private final List<String> todesLog = new ArrayList<>();
    private final List<String> killLog  = new ArrayList<>();
    private final List<String> duelLog  = new ArrayList<>();

    public SpielerDaten(String name, int startHerzen, int duelAnzahl) {
        this.uuid               = null;
        this.name               = name;
        this.herzen             = Math.max(0, startHerzen);
        this.maxHerzen          = Math.max(0, startHerzen);
        this.aufLinkedHeart     = false;
        this.ausgeschieden      = false;
        this.linkedHeartPartner = "";
        this.duelAnzahl         = Math.max(0, duelAnzahl);
        this.bannBis            = 0L;
    }

    public boolean verlierHerz() {
        if (herzen > 0) herzen--;
        if (herzen <= 0 && !aufLinkedHeart) {
            aufLinkedHeart = true;
            return true;
        }
        return false;
    }

    public boolean hatPartner() {
        return linkedHeartPartner != null && !linkedHeartPartner.isEmpty();
    }

    public String getHerzAnzeige(boolean partnerAufLinkedHeart) {
        if (aufLinkedHeart) return "";
        String farbe = partnerAufLinkedHeart ? "§c" : "§b";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < maxHerzen; i++) {
            sb.append(i < herzen ? farbe + "❤ " : "§8❤ ");
        }
        return sb.toString().stripTrailing();
    }

    public String getHerzAnzeige() { return getHerzAnzeige(false); }

    // ── Bann-Helfer ──────────────────────────────────────────────────────────

    /** true wenn Spieler gerade temporär gebannt ist (und Bann noch nicht abgelaufen) */
    public boolean isTempGebannt() {
        return bannBis > 0 && System.currentTimeMillis() < bannBis;
    }

    /** true wenn Spieler permanent gebannt ist */
    public boolean isPermaBan() {
        return bannBis == -1L;
    }

    /** true wenn irgendeine Bann-Form aktiv ist */
    public boolean isBannAktiv() {
        return isPermaBan() || isTempGebannt();
    }

    /** Verbleibende Bann-Zeit als lesbaren String, z.B. "2d 3h 15m" */
    public String getBannRestZeit() {
        if (isPermaBan()) return "Permanent";
        if (!isTempGebannt()) return "–";
        long rest = bannBis - System.currentTimeMillis();
        long s = rest / 1000;
        long m = s / 60; s %= 60;
        long h = m / 60; m %= 60;
        long d = h / 24; h %= 24;
        StringBuilder sb = new StringBuilder();
        if (d > 0) sb.append(d).append("d ");
        if (h > 0) sb.append(h).append("h ");
        if (m > 0) sb.append(m).append("m ");
        if (s > 0 || sb.isEmpty()) sb.append(s).append("s");
        return sb.toString().trim();
    }

    // ── Stats ────────────────────────────────────────────────────────────────

    public void addTodEintrag(String e)  { todesLog.add(e); }
    public void addKillEintrag(String e) { killLog.add(e); }
    public void addDuelEintrag(String e) { duelLog.add(e); }

    public List<String> getTodesLog() { return todesLog; }
    public List<String> getKillLog()  { return killLog; }
    public List<String> getDuelLog()  { return duelLog; }

    public int getKills()           { return killLog.size(); }
    public int getTode()            { return todesLog.size(); }
    public int getDuelSiege()       { return (int) duelLog.stream().filter(e -> e.contains("SIEG")).count(); }
    public int getDuelNiederlagen() { return (int) duelLog.stream().filter(e -> e.contains("NIEDERLAGE")).count(); }

    // ── Getter / Setter ──────────────────────────────────────────────────────

    public UUID   getUuid()                       { return uuid; }
    public void   setUuid(UUID uuid)              { this.uuid = uuid; }
    public String getName()                       { return name; }
    public void   setName(String name)            { this.name = name; }
    public int    getHerzen()                     { return herzen; }
    public void   setHerzen(int h)                { this.herzen = Math.max(0, Math.min(maxHerzen, h)); }
    public int    getMaxHerzen()                  { return maxHerzen; }
    public void   setMaxHerzen(int m)             {
        this.maxHerzen = Math.max(0, m);
        this.herzen = Math.min(this.herzen, this.maxHerzen);
    }
    public boolean isAufLinkedHeart()             { return aufLinkedHeart; }
    public void   setAufLinkedHeart(boolean b)    { this.aufLinkedHeart = b; }
    public boolean isAusgeschieden()              { return ausgeschieden; }
    public void   setAusgeschieden(boolean b)     { this.ausgeschieden = b; }
    public String getLinkedHeartPartner()         { return linkedHeartPartner == null ? "" : linkedHeartPartner; }
    public void   setLinkedHeartPartner(String p) { this.linkedHeartPartner = p == null ? "" : p; }
    public int    getDuelAnzahl()                 { return duelAnzahl; }
    public void   setDuelAnzahl(int d)            { this.duelAnzahl = Math.max(0, d); }
    public long   getBannBis()                    { return bannBis; }
    public void   setBannBis(long ts)             { this.bannBis = ts; }
}