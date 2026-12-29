package simplepets.brainsynder.nms;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import simplepets.brainsynder.nms.helper.VersionTranslator;

public class NMSVersionTranslator implements VersionTranslator {
    @Override
    public String getVersionIdentifier() {
        return "1.21.11";
    }

    @Override
    public void setInvulnerable (Entity entity, boolean invulnerable) {
        entity.setInvulnerable(invulnerable);
    }

    @Override
    public void setLookAt (Mob mob, double x, double y, double z) {
        mob.getLookControl().setLookAt(x, y, z);
    }
}
