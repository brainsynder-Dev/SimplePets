package simplepets.brainsynder.nms.entity.list;

import net.minecraft.world.entity.EntityTypes;
import org.bsdevelopment.pluginutils.version.VersionLimit;
import simplepets.brainsynder.api.entity.hostile.IEntityFrostbitePet;
import simplepets.brainsynder.api.pet.PetType;
import simplepets.brainsynder.api.user.PetUser;

/**
 * NMS: {@link net.minecraft.world.entity.monster.zombie.Frostbite}
 */
@VersionLimit(min = {26, 4, 0})
public class EntityFrostbitePet extends EntityZombiePet implements IEntityFrostbitePet {
    public EntityFrostbitePet(PetType type, PetUser user) {
        super(EntityTypes.FROSTBITE, type, user);
    }
}
