package simplepets.brainsynder.nms.entity.list;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import org.bsdevelopment.nbt.StorageTagCompound;
import org.bsdevelopment.pluginutils.libs.json.JsonObject;
import simplepets.brainsynder.api.entity.hostile.IEntityZombiePet;
import simplepets.brainsynder.api.pet.PetDataRegistry;
import simplepets.brainsynder.api.pet.PetType;
import simplepets.brainsynder.api.user.PetUser;
import simplepets.brainsynder.nms.EntitySelector;
import simplepets.brainsynder.nms.entity.EntityPetOverride;
import simplepets.brainsynder.nms.utils.PetDataAccess;

import static simplepets.brainsynder.api.pet.PetDataRegistry.ARMS;
import static simplepets.brainsynder.api.pet.PetDataRegistry.SHAKE;

/**
 * NMS: {@link net.minecraft.world.entity.monster.zombie.Zombie}
 */
public class EntityZombiePet extends EntityPetOverride implements IEntityZombiePet {
    private static final EntityDataAccessor<Boolean> BABY = SynchedEntityData.defineId(EntityZombiePet.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> UNKNOWN = SynchedEntityData.defineId(EntityZombiePet.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DROWN_CONVERTING = SynchedEntityData.defineId(EntityZombiePet.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> FROSTBITE_CONVERTING = SynchedEntityData.defineId(EntityZombiePet.class, EntityDataSerializers.BOOLEAN);

    public EntityZombiePet(PetType type, PetUser user) {
        this(EntitySelector.ZOMBIE, type, user);
    }
    public EntityZombiePet (EntityType<? extends Mob> entitytypes, PetType type, PetUser user) {
        super(entitytypes, type, user);
    }

    @Override
    public void fetchPetData(JsonObject data) {
        super.fetchPetData(data);
        data.add("raised-arms", isArmsRaised());
        data.add("baby", isBabySafe());
        data.add("shaking", isShaking());
    }

    @Override
    public void populateDataAccess(PetDataAccess dataAccess) {
        super.populateDataAccess(dataAccess);
        dataAccess.define(BABY, false);
        dataAccess.define(UNKNOWN, 0);
        dataAccess.define(DROWN_CONVERTING, false);
        dataAccess.define(FROSTBITE_CONVERTING, false);
    }

    @Override
    public StorageTagCompound asCompound() {
        StorageTagCompound object = super.asCompound();
        object.setBoolean(ARMS.namespace(), isArmsRaised());
        object.setBoolean(PetDataRegistry.BABY.namespace(), isBabySafe());
        object.setBoolean(SHAKE.namespace(), isShaking());
        return object;
    }

    @Override
    public void applyCompound(StorageTagCompound object) {
        if (object.hasKey(ARMS.namespace())) setArmsRaised(object.getBoolean(ARMS.namespace(), false));
        if (object.hasKey(PetDataRegistry.BABY.namespace())) setBabySafe(object.getBoolean(PetDataRegistry.BABY.namespace(), false));
        if (object.hasKey(SHAKE.namespace())) setShaking(object.getBoolean(SHAKE.namespace(), false));
        super.applyCompound(object);
    }

    @Override
    public void setArmsRaised(boolean flag) {
        super.setAggressive(flag);
    }

    @Override
    public boolean isArmsRaised() {
        return super.isAggressive();
    }

    @Override
    public boolean isShaking() {
        return entityData.get(DROWN_CONVERTING);
    }

    @Override
    public void setShaking(boolean shaking) {
        entityData.set(DROWN_CONVERTING, shaking);
    }

    @Override
    public boolean isBabySafe() {
        return entityData.get(BABY);
    }

    @Override
    public void setBabySafe(boolean flag) {
        entityData.set(BABY, flag);
    }
}
