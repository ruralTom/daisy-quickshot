package com.daisy.quickshot;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Conversion tables. Each unit carries a factor to its category base plus an
 * offset (only temperature needs one). Every unit is toggleable in settings;
 * {@link #on} just seeds the default set.
 */
public final class Units {

    /** Measurement systems, in the order the picker groups them. */
    public static final int SI = 0, US = 1, OTHER = 2;

    public static final class U {
        /** Stable key for prefs. Equals {@link #sym} unless the unit is a variant. */
        public final String id;
        /** What the readout, chips and formula show. Two units may share one. */
        public final String sym;
        /** The label in the pickers. */
        public final String name;
        /** What people type when they mean this unit ("inch", "foot"). */
        public final String alias;
        public final double factor;
        public final double offset;
        public final boolean on;
        /** Carpenter's fractions when this unit is the TO side. */
        public final boolean frac;
        /** Cooking fractions — 1/3 and 2/3 exist, and no unit mark is added. */
        public final boolean cook;
        /** Which system of measurement: {@link #SI}, {@link #US} or {@link #OTHER}. */
        public final int sys;

        U(String id, String sym, String name, String alias, double factor, double offset,
          boolean on, boolean frac, boolean cook, int sys) {
            this.id = id; this.sym = sym; this.name = name; this.alias = alias;
            this.factor = factor; this.offset = offset; this.on = on;
            this.frac = frac; this.cook = cook; this.sys = sys;
        }

        public double toBase(double v) { return v * factor + offset; }
        public double fromBase(double b) { return (b - offset) / factor; }
    }

    public static final class Cat {
        public final String id;
        public final String name;
        public U[] units;
        /** False for categories where "smallest to largest" is meaningless. */
        public final boolean grouped;
        Cat(String id, String name, U... units) {
            this(id, name, true, units);
        }
        Cat(String id, String name, boolean grouped, U... units) {
            this.id = id; this.name = name; this.grouped = grouped; this.units = units;
        }
        public U bySym(String s) {
            for (U u : units) if (u.sym.equals(s)) return u;
            return units[0];
        }

        /** Exact id lookup — the only unambiguous one, since variants share a symbol. */
        public U byId(String s) {
            for (U u : units) if (u.id.equals(s)) return u;
            return null;
        }
    }

    private static U u(String sym, String name, double f, boolean on) {
        return u(sym, name, f, SI, on);
    }

    private static U u(String sym, String name, double f, int sys, boolean on) {
        return new U(sym, sym, name, name, f, 0, on, false, false, sys);
    }

    /** Temperature: factor plus offset, so it is declared rather than sorted. */
    private static U t(String sym, String name, double f, double off, int sys, boolean on) {
        return new U(sym, sym, name, name, f, off, on, false, false, sys);
    }

    /**
     * A unit that shares a symbol with another one. Inches and feet exist twice:
     * once reading as a tape measure ("10 3/8"), once as a plain decimal. Same
     * maths, different label, chosen from the unit list instead of a global switch.
     */
    private static U v(String id, String sym, String name, String alias,
                       double f, int sys, boolean on, boolean frac, boolean cook) {
        return new U(id, sym, name, alias, f, 0, on, frac, cook, sys);
    }

    public static final Cat[] CATS = {
        new Cat("LENGTH", "Length",
            u("mm",  "millimetre",   0.001,        true),
            u("cm",  "centimetre",   0.01,         true),
            u("m",   "metre",        1,            true),
            u("km",  "kilometre",    1000,         true),
            v("in",  "in", "inches (fractional)", "inch", 0.0254, US, true, true, false),
            v("in_dec", "in", "inches (decimal)", "inch", 0.0254, US, true, false, false),
            v("ft",  "ft", "feet (fractional)",   "foot", 0.3048, US, true, true, false),
            v("ft_dec", "ft", "feet (decimal)",   "foot", 0.3048, US, true, false, false),
            u("yd",  "yard",         0.9144,    US,   true),
            u("mi",  "mile",         1609.344,  US,   true),
            u("nmi", "nautical mile",1852,      OTHER,false)),

        new Cat("MASS", "Mass",
            u("mg", "milligram",0.000001,    true),
            u("g",  "gram",     0.001,       true),
            u("kg", "kilogram", 1,           true),
            u("t",  "tonne",    1000,        false),
            u("lb", "pound",    0.45359237,  US, true),
            u("oz", "ounce",    0.028349523, US, true),
            u("st", "stone",    6.35029318,  US, false)),

        new Cat("VOLUME", "Volume",
            u("mL",   "millilitre",   0.001,         true),
            u("L",    "litre",        1,             true),
            u("m\u00B3", "cubic metre", 1000,        false),
            v("tsp",  "tsp",  "teaspoon",   "teaspoon",   0.0049289216, US, true, true, true),
            v("tbsp", "tbsp", "tablespoon", "tablespoon", 0.0147867648, US, true, true, true),
            u("in\u00B3","cubic inch",  0.016387064, false),
            u("floz", "fluid ounce",  0.0295735296, US, true),
            v("cup",  "cup",  "cup",  "cup",   0.2365882365, US, true, true, true),
            u("pt",   "pint",         0.473176473, US, true),
            u("qt",   "quart",        0.946352946, US, true),
            u("gal",  "gallon",       3.785411784, US, true),
            u("ft\u00B3","cubic foot",  28.316846592,false)),

        new Cat("TEMP", "Temperature",
            false,
            t("\u00B0C", "Celsius",    1,     0,                    SI, true),
            t("\u00B0F", "Fahrenheit", 5.0 / 9.0, -17.77777777777778, US, true),
            t("K",       "Kelvin",     1,     -273.15,               SI, false)),

        new Cat("AREA", "Area",
            u("cm\u00B2", "square cm",    0.0001,        false),
            u("m\u00B2",  "square metre", 1,             true),
            u("ha",       "hectare",      10000,         false),
            u("in\u00B2", "square inch",  0.00064516,    US, true),
            u("ft\u00B2", "square foot",  0.09290304,    US, true),
            u("yd\u00B2", "square yard",  0.83612736,    US, false),
            u("acre",     "acre",         4046.8564224,  US, false)),

        new Cat("SPEED", "Speed",
            u("km/h", "km/hour",       0.2777777778, true),
            u("m/s",  "metres/second", 1,          true),
            u("ft/s", "feet/second",   0.3048,     US, false),
            u("mph",  "miles/hour",    0.44704,    US, true),
            u("kn",   "knot",          0.5144444444, OTHER, false)),

        new Cat("TIME", "Time",
            u("ms",  "millisecond", 0.001,     false),
            u("s",   "second",      1,         true),
            u("min", "minute",      60,        true),
            u("h",   "hour",        3600,      true),
            u("day", "day",         86400,     true),
            u("wk",  "week",        604800,    true),
            u("yr",  "year",        31557600,  true)),

        new Cat("DATA", "Data",
            u("bit", "bit",        0.125,          false),
            u("B",   "byte",       1,              true),
            u("KB",  "kilobyte",   1000,           true),
            u("MB",  "megabyte",   1000000,        true),
            u("GB",  "gigabyte",   1000000000,     true),
            u("TB",  "terabyte",   1000000000000.0,true),
            u("KiB", "kibibyte",   1024,      OTHER, false),
            u("MiB", "mebibyte",   1048576,   OTHER, false),
            u("GiB", "gibibyte",   1073741824,OTHER, false)),

        new Cat("PRESSURE", "Pressure",
            u("Pa",   "pascal",     1,            false),
            u("mmHg", "mm mercury", 133.322387,   false),
            u("kPa",  "kilopascal", 1000,         true),
            u("bar",  "bar",        100000,       true),
            u("inHg", "in mercury", 3386.38816,  US, false),
            u("psi",  "psi",        6894.757293,  US, true),
            u("atm",  "atmosphere", 101325, OTHER, true)),

        new Cat("ENERGY", "Energy",
            u("J",    "joule",      1,           true),
            u("cal",  "calorie",    4.184,       false),
            u("kJ",   "kilojoule",  1000,        true),
            u("Wh",   "watt hour",  3600,        false),
            u("kcal", "kilocalorie",4184,        true),
            u("kWh",  "kilowatt hour", 3600000,  true),
            u("ftlb", "foot pound", 1.355817948, US, false),
            u("BTU",  "BTU",        1055.05585, US, false)),

        new Cat("POWER", "Power",
            u("W",  "watt",       1,      true),
            u("kW", "kilowatt",   1000,   true),
            u("hp", "horsepower", 745.699872, US, true)),

        new Cat("ANGLE", "Angle",
            u("grad", "gradian", 0.9,             OTHER, false),
            u("deg",  "degree", 1,                OTHER, true),
            u("rad",  "radian", 57.29577951308232,OTHER, true),
            u("turn", "turn",   360,              OTHER, false)),

        new Cat("FUEL", "Fuel economy",
            false,
            u("mpg",     "miles/gallon", 1,           true),
            u("mpgUK",   "miles/gallon UK", 0.832674185, US, false),
            u("km/L",    "km/litre",    2.352145833,  true),
            u("L/100km", "litres/100km", -232.215,    true)),
    };

    static {
        // Grouped categories read metric first, then US/imperial, then the rest,
        // each smallest unit first. Stable, so entries sharing a factor keep the
        // order they are declared in (fractional inches before decimal ones).
        for (Cat c : CATS) {
            if (!c.grouped) continue;
            List<U> sorted = new ArrayList<>();
            for (U u : c.units) sorted.add(u);
            sorted.sort((a, b) -> a.sys != b.sys ? a.sys - b.sys
                    : Double.compare(a.factor, b.factor));
            c.units = sorted.toArray(new U[0]);
        }
    }
    private Units() {}

    /** Header above a block of units in the picker. */
    public static String sysName(int sys) {
        switch (sys) {
            case SI: return "METRIC";
            case US: return "US / IMPERIAL";
            default: return "OTHER";
        }
    }

    public static Cat cat(String id) {
        for (Cat c : CATS) if (c.id.equals(id)) return c;
        return CATS[0];
    }

    /** Which category a unit belongs to. Identity comparison, not symbol. */
    public static Cat catOf(U target) {
        if (target != null) {
            for (Cat c : CATS) for (U u : c.units) if (u == target) return c;
        }
        return CATS[0];
    }

    /**
     * Guess the unit a blob of text refers to \u2014 "cm", "inches", "\u00B0F", "lbs".
     * Symbols win over names so "in" means inches and not something a name
     * happens to contain. Returns null when nothing plausible is there.
     */
    public static U sniff(String raw) {
        if (raw == null) return null;
        String t = raw.trim();
        while (t.length() > 0 && ".,;:)]}\u00B0".indexOf(t.charAt(t.length() - 1)) >= 0) {
            t = t.substring(0, t.length() - 1).trim();
        }
        if (t.length() < 1 || t.length() > 24) return null;
        String low = t.toLowerCase(Locale.ROOT);

        // 1. exact symbol, case-insensitive
        for (Cat c : CATS) {
            for (U u : c.units) if (low.equals(u.sym.toLowerCase(Locale.ROOT))) return u;
        }
        // 2. symbol with a sloppy plural, "kgs", "lbs"
        if (low.endsWith("s")) {
            String sing = low.substring(0, low.length() - 1);
            for (Cat c : CATS) {
                for (U u : c.units) if (sing.equals(u.sym.toLowerCase(Locale.ROOT))) return u;
            }
        }
        // 3. full unit name, with -s and -es plurals: "inch/inches", "kilometres"
        for (Cat c : CATS) {
            for (U u : c.units) {
                String nm = u.alias.toLowerCase(Locale.ROOT);
                if (low.equals(nm) || low.equals(nm + "s") || low.equals(nm + "es")) return u;
            }
        }
        // 4. things people type that match no symbol or name
        switch (low) {
            case "c": case "celsius": case "centigrade": return find("TEMP", "\u00B0C");
            case "f": case "fahrenheit":                return find("TEMP", "\u00B0F");
            case "k": case "kelvin":                    return find("TEMP", "K");
            case "kilo": case "kilos":                  return find("MASS", "kg");
            case "foot": case "feet":                   return find("LENGTH", "ft");
            case "square metre":                        return find("AREA", "m\u00B2");
            default: return null;
        }
    }

    /** Exact symbol lookup inside one category, null if absent. */
    private static U find(String catId, String sym) {
        for (Cat c : CATS) {
            if (!c.id.equals(catId)) continue;
            for (U u : c.units) if (u.sym.equals(sym)) return u;
        }
        return null;
    }

    /**
     * Fuel economy is reciprocal, not linear, so it gets its own path.
     * Everything else is factor+offset.
     */
    public static double convert(double v, Cat c, U from, U to) {
        if (c.id.equals("FUEL")) return fuel(v, from.sym, to.sym);
        return to.fromBase(from.toBase(v));
    }

    private static double fuel(double v, String a, String b) {
        if (a.equals(b)) return v;
        if (v == 0) return 0;
        double kml;
        switch (a) {
            case "mpg":   kml = v / 2.352145833; break;
            case "mpgUK": kml = v / 2.824809363; break;
            case "km/L":  kml = v; break;
            default:      kml = v == 0 ? 0 : 100.0 / v; break; // L/100km
        }
        switch (b) {
            case "mpg":   return kml * 2.352145833;
            case "mpgUK": return kml * 2.824809363;
            case "km/L":  return kml;
            default:      return kml == 0 ? 0 : 100.0 / kml;
        }
    }

    // ---- enabled-unit bookkeeping ----

    public static Set<String> enabled(Prefs p, Cat c) {
        if (!p.unitsMigrated()) migrateV2(p);
        if (!p.spoonsAdded()) addNewDefaults(p);
        String raw = p.enabledUnits(c.id);
        Set<String> set = new LinkedHashSet<>();
        if (raw == null) {
            for (U u : c.units) if (u.on) set.add(u.id);
            if (set.isEmpty()) set.add(c.units[0].id);
            return set;
        }
        if (raw.isEmpty()) return set;
        for (String s : raw.split("\u0001")) {
            for (U u : c.units) if (u.id.equals(s)) set.add(s);
        }
        if (set.isEmpty()) set.add(c.units[0].id);
        return set;
    }

    /**
     * Lists saved before this release hold symbols. Both inches entries share
     * "in", so a stored "in" only ever named the fractional one; add the
     * decimal twin once, while leaving deliberately disabled units alone.
     */
    private static void migrateV2(Prefs p) {
        for (Cat c : CATS) {
            String raw = p.enabledUnits(c.id);
            if (raw == null || raw.isEmpty()) continue;
            Set<String> ids = new LinkedHashSet<>();
            for (String s : raw.split("\u0001")) ids.add(s);
            boolean changed = false;
            for (U u : c.units) {
                if (u.id.equals(u.sym)) continue;
                if (ids.contains(u.sym) && !ids.contains(u.id)) { ids.add(u.id); changed = true; }
            }
            if (changed) setEnabled(p, c, ids);
        }
        p.unitsMigrated(true);
    }

    /**
     * Spoons arrived in 0.4.3, after most lists were already saved. Add them to
     * any category the user has actually curated, since an absent id there can
     * only mean "did not exist yet". Empty lists mean "deliberately none".
     */
    private static void addNewDefaults(Prefs p) {
        Cat vol = byId("VOLUME");
        String raw = vol == null ? null : p.enabledUnits(vol.id);
        if (raw != null && !raw.isEmpty()) {
            Set<String> ids = new LinkedHashSet<>();
            for (String s : raw.split("\u0001")) ids.add(s);
            if (ids.add("tsp") | ids.add("tbsp")) setEnabled(p, vol, ids);
        }
        p.spoonsAdded(true);
    }

    public static void setEnabled(Prefs p, Cat c, Set<String> set) {
        StringBuilder sb = new StringBuilder();
        for (U u : c.units) {
            if (set.contains(u.id)) {
                if (sb.length() > 0) sb.append('\u0001');
                sb.append(u.id);
            }
        }
        p.enabledUnits(c.id, sb.toString());
    }

    public static List<U> visible(Prefs p, Cat c) {
        Set<String> on = enabled(p, c);
        List<U> out = new ArrayList<>();
        for (U u : c.units) if (on.contains(u.id)) out.add(u);
        return out;
    }

    /**
     * Resolve a stored key. Old prefs hold bare symbols ("ft"), newer ones hold
     * ids ("ft_dec"); a symbol only ever reaches the first match, so anything
     * ambiguous keeps resolving to the fractional reading it was saved as.
     * Only enabled units are considered — an unticked one is not in the picker
     * any more, so falling back to it would leave an unreachable choice on
     * screen.
     */
    public static U pick(Prefs p, Cat c, String key) {
        List<U> vis = visible(p, c);
        for (U u : vis) if (u.id.equals(key)) return u;
        for (U u : vis) if (u.sym.equals(key)) return u;
        return vis.isEmpty() ? c.units[0] : vis.get(0);
    }

    // ---- category order / visibility ----

    /** Categories in the user's order, minus anything hidden. Never empty. */
    public static List<Cat> ordered(Prefs p) {
        Set<String> hidden = new LinkedHashSet<>();
        String h = p.catHidden();
        if (h != null && !h.isEmpty()) {
            for (String s : h.split(",")) if (!s.isEmpty()) hidden.add(s);
        }
        List<Cat> out = new ArrayList<>();
        String raw = p.catOrder();
        if (raw != null && !raw.isEmpty()) {
            for (String id : raw.split(",")) {
                if (id.isEmpty() || hidden.contains(id)) continue;
                Cat c = byId(id);
                if (c != null && !out.contains(c)) out.add(c);
            }
        }
        for (Cat c : CATS) {
            if (!out.contains(c) && !hidden.contains(c.id)) out.add(c);
        }
        if (out.isEmpty()) out.add(CATS[0]);
        return out;
    }

    private static Cat byId(String id) {
        for (Cat c : CATS) if (c.id.equals(id)) return c;
        return null;
    }

    /** Every category in the user's order, hidden ones included — for settings. */
    public static List<Cat> allOrdered(Prefs p) {
        List<Cat> all = new ArrayList<>();
        String raw = p.catOrder();
        if (raw != null && !raw.isEmpty()) {
            for (String id : raw.split(",")) {
                Cat c = byId(id);
                if (c != null && !all.contains(c)) all.add(c);
            }
        }
        for (Cat c : CATS) if (!all.contains(c)) all.add(c);
        return all;
    }

    public static void storeOrder(Prefs p, List<Cat> list) {
        StringBuilder sb = new StringBuilder();
        for (Cat c : list) {
            if (sb.length() > 0) sb.append(',');
            sb.append(c.id);
        }
        p.catOrder(sb.toString());
    }

    public static boolean isHidden(Prefs p, Cat c) {
        String h = p.catHidden();
        if (h == null || h.isEmpty()) return false;
        for (String s : h.split(",")) if (c.id.equals(s)) return true;
        return false;
    }

    public static void setHidden(Prefs p, Cat c, boolean hidden) {
        Set<String> hiddenIds = new LinkedHashSet<>();
        String h = p.catHidden();
        if (h != null && !h.isEmpty()) {
            for (String s : h.split(",")) if (!s.isEmpty()) hiddenIds.add(s);
        }
        if (hidden) {
            // never let the picker go empty
            if (ordered(p).size() <= 1 && !isHidden(p, c)) return;
            hiddenIds.add(c.id);
        } else {
            hiddenIds.remove(c.id);
        }
        StringBuilder sb = new StringBuilder();
        for (String s : hiddenIds) {
            if (sb.length() > 0) sb.append(',');
            sb.append(s);
        }
        p.catHidden(sb.toString());
    }

    /** Move a category one slot earlier (-1) or later (+1) in the stored order. */
    public static void move(Prefs p, Cat target, int dir) {
        List<Cat> all = new ArrayList<>();
        String raw = p.catOrder();
        if (raw != null && !raw.isEmpty()) {
            for (String id : raw.split(",")) {
                Cat c = byId(id);
                if (c != null && !all.contains(c)) all.add(c);
            }
        }
        for (Cat c : CATS) if (!all.contains(c)) all.add(c);
        int i = all.indexOf(target);
        int j = i + dir;
        if (i < 0 || j < 0 || j >= all.size()) return;
        all.remove(i);
        all.add(j, target);
        storeOrder(p, all);
    }
}
