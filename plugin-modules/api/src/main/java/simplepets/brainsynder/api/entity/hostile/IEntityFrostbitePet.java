package simplepets.brainsynder.api.entity.hostile;

import org.bsdevelopment.pluginutils.version.VersionLimit;
import simplepets.brainsynder.api.entity.misc.EntityPetType;
import simplepets.brainsynder.api.pet.PetType;

@VersionLimit(min = {26, 4, 0})
@EntityPetType(petType = PetType.FROSTBITE)
public interface IEntityFrostbitePet extends IEntityZombiePet {
}
