package dev.realgore;

import java.util.ArrayList;
import java.util.List;

/** Per-entity gore state: wounds, blood on clothes, blood on the held weapon. */
public final class EntityGore {
    public final List<Wound> wounds = new ArrayList<>();
    /** 0..1 blood soaked into clothing. Washed away by water, NOT by sleeping. */
    public float clothBlood;
    /** 0..1 blood on the held weapon. */
    public float weaponBlood;
    public String weaponItem = "";
    public int headPunches;
    public int headPunchWindow;
    public int missingTicks;

    public void add(Wound w) {
        wounds.add(w);
        while (wounds.size() > 14) {
            wounds.remove(0).dead = true;
        }
    }

    public void clearWounds() {
        for (Wound w : wounds) w.dead = true;
        wounds.clear();
    }

    /** Max severity in a region. cutLike=true -> cuts / nosebleeds, false -> bruises. */
    public float sev(Region r, boolean cutLike) {
        float m = 0f;
        for (Wound w : wounds) {
            boolean isBruise = w.type == Wound.Type.BRUISE;
            if (w.region == r && isBruise != cutLike) {
                m = Math.max(m, w.severity);
            }
        }
        return m;
    }
}
