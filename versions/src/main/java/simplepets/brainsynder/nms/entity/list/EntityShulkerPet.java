package simplepets.brainsynder.nms.entity.list;

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.bsdevelopment.nbt.StorageTagCompound;
import org.bsdevelopment.pluginutils.libs.json.JsonObject;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import simplepets.brainsynder.api.entity.hostile.IEntityShulkerPet;
import simplepets.brainsynder.api.entity.misc.IEntityControllerPet;
import simplepets.brainsynder.api.other.ParticleHandler;
import simplepets.brainsynder.api.pet.CommandReason;
import simplepets.brainsynder.api.pet.PetType;
import simplepets.brainsynder.api.plugin.SimplePets;
import simplepets.brainsynder.api.user.PetUser;
import simplepets.brainsynder.api.wrappers.ColorWrapper;
import simplepets.brainsynder.nms.EntitySelector;
import simplepets.brainsynder.nms.entity.special.EntityControllerPet;
import simplepets.brainsynder.nms.entity.special.EntityGhostStand;
import simplepets.brainsynder.nms.helper.VersionHelper;

import java.util.*;
import java.util.function.Function;

import static simplepets.brainsynder.api.pet.PetDataRegistry.SILENT;
import static simplepets.brainsynder.api.pet.PetDataRegistry.VISIBLE;

public class EntityShulkerPet extends Shulker implements IEntityShulkerPet {
    private Map<String, StorageTagCompound> additional;

    private EntityControllerPet pet;
    private EntityGhostStand ghostStand;

    private boolean visible = true;
    private boolean frozen = false;
    private boolean isGlowing = false;
    private ChatColor glowColor = ChatColor.WHITE;
    private PetUser user;

    private boolean rainbow = false; // Off by default
    private boolean closed = true; // Closed by default
    private int toggle = 0;

    public EntityShulkerPet(ServerLevel world) {
        super(EntitySelector.SHULKER, world);
    }

    public EntityShulkerPet(EntityControllerPet pet, EntityGhostStand ghostStand, PetUser user) {
        super(EntitySelector.SHULKER, pet.level());
        this.pet = pet;
        this.ghostStand = ghostStand;
        pet.setBabySafe(true);
        this.user = user;
        this.additional = new HashMap<>();
    }

    @Override
    public void fetchPetDebugInformation(JsonObject debugInfo) {
        if (!isRainbow()) debugInfo.add("color", getColorWrapper().name());
        debugInfo.add("rainbow", isRainbow());
        debugInfo.add("closed", isShulkerClosed());
    }

    @Override
    public EntityType<?> getType() {
        return EntitySelector.SHULKER;
    }

    public static EntityShulkerPet spawn(Location location, EntityControllerPet pet, EntityGhostStand ghostStand) {
        EntityShulkerPet shulker = new EntityShulkerPet(pet, ghostStand, pet.getPetUser());
        shulker.setPos(location.getX(), location.getY(), location.getZ());
        VersionHelper.VERSION_TRANSLATOR.setInvulnerable(shulker, true);
        shulker.setNoAi(true);
        shulker.persist = true;
        VersionHelper.addEntity(((CraftWorld) location.getWorld()).getHandle(), shulker, CreatureSpawnEvent.SpawnReason.CUSTOM);
        pet.setIgnoreVanish(true);
        return shulker;
    }

    @Override
    public void togglePetHatTask(boolean value) {
        if (!value) {
            ghostStand.getBukkitEntity().addPassenger(this.getBukkitEntity());
        }
    }

    @Override
    public void travel(Vec3 vec3d) {
        pet.travel(vec3d);
    }

    @Override
    public org.bukkit.entity.EntityType getPetEntityType() {
        return org.bukkit.entity.EntityType.SHULKER;
    }

    @Override
    public boolean isFrozen() {
        return isFullyFrozen();
    }

    @Override
    public void setFrozen(boolean frozen) {
        this.frozen = frozen;
        setTicksFrozen(frozen ? 150 : 0);
    }

    @Override
    public boolean isPetVisible() {
        return visible;
    }

    @Override
    public void setPetVisible(boolean visible) {
        this.visible = visible;
        setInvisible(!visible);
    }

    @Override
    public void setGlowColor(ChatColor glowColor) {
        if (this.glowColor == glowColor) return; // No need for redundant setting

        this.glowColor = glowColor;
    }

    @Override
    public ChatColor getGlowColor() {
        return glowColor;
    }

    @Override
    public boolean isShulkerClosed() {
        return closed;
    }

    @Override
    public void setShulkerClosed(boolean var) {
        closed = var;

        int value = 100;
        if (var) value = 0;
        setRawPeekAmount(value);
    }

    @Override
    public boolean isRainbow() {
        return rainbow;
    }

    @Override
    public void setRainbow(boolean rainbow) {
        this.rainbow = rainbow;
    }

    @Override
    public void setColorWrapper(ColorWrapper color) {
        getEntityData().set(DATA_COLOR_ID, ((color == null) || (color == ColorWrapper.NONE)) ? 16 : (byte)color.getWoolData());
    }

    @Override
    public ColorWrapper getColorWrapper() {
        byte rawColor = getEntityData().get(DATA_COLOR_ID);
        if (rawColor == 16) return ColorWrapper.NONE;
        return ColorWrapper.getByWoolData(rawColor);
    }

    /**
     * Runs per-tick
     *
     * Search for: this.world.methodProfiler.a("entityBaseTick");
     * Class: Entity
     */
    @Override
    public void tick() {
        super.tick();
        Entity bukkitEntity = this.getBukkitEntity();
        if ((this.pet == null)
                || (pet.getBukkitEntity().isDead())
                || (!pet.getBukkitEntity().isValid())) {
            VersionHelper.killEntity(this, (ServerLevel) level());
            return;
        }

        // Handles all other Pet Tasks...
        if (user == null
                || user.getPlayer() == null
                || !user.getPlayer().isOnline()
                || !user.hasPet(PetType.SHULKER)) {
            if (bukkitEntity != null)
                bukkitEntity.remove();
            return;
        }
        if ((!this.closed) && (getRawPeekAmount() < 100)) setRawPeekAmount(100);

        if (this.frozen && (getTicksFrozen() < 140)) setTicksFrozen(150);

        // Updates the size of the controller
        if (!pet.isBabySafe()) pet.setBabySafe(true);
        if (isInvisible()) {
            if (!isGlowing) glowHandler(getPetUser().getPlayer(), true);
        } else {
            if (isGlowing) glowHandler(getPetUser().getPlayer(), false);
        }

        if (rainbow) {
            if (toggle == 4) {
                setColorWrapper(ColorWrapper.getNext(getColorWrapper()));
                getPetUser().updateDataMenu();
                toggle = 0;
            }
            toggle++;
        }
    }

    private void glowHandler(Player player, boolean glow) {
        try {
            Entity entity = getEntity();
            if (this instanceof IEntityControllerPet) {
                entity = ((IEntityControllerPet) this).getVisibleEntity().getEntity();
            }
            isGlowing = glow;
        } catch (Exception ignored) {}
    }

    @Override
    public void teleportToOwner() {
        user.getUserLocation().ifPresent(location -> {
            setPos(location.getX(), location.getY(), location.getZ());
            pet.setPos(location.getX(), location.getY(), location.getZ());
            SimplePets.getPetUtilities().runPetCommands(CommandReason.TELEPORT, user, getPetType());
            SimplePets.getParticleHandler().sendParticle(ParticleHandler.Reason.TELEPORT, user.getPlayer(), location);
        });
    }

    @Override
    public void handleAdditionalStorage(String pluginKey, Function<StorageTagCompound, StorageTagCompound> compound) {
        additional.put(pluginKey, compound.apply(additional.getOrDefault(pluginKey, new StorageTagCompound())));
    }

    @Override
    public UUID getOwnerUUID() {
        return user.getOwnerUUID();
    }

    @Override
    public PetUser getPetUser() {
        return user;
    }

    @Override
    public PetType getPetType() {
        return PetType.SHULKER;
    }

    @Override
    public org.bukkit.entity.Shulker getEntity() {
        return (org.bukkit.entity.Shulker) this.getBukkitEntity();
    }

    @Override
    public boolean attachOwner() {
        ejectPassengers();
        var owner = user.getPlayer();
        if (owner != null) {
            SimplePets.getPetUtilities().runPetCommands(CommandReason.RIDE, user, getPetType());
            return this.getBukkitEntity().addPassenger(owner);
        }
        return false;
    }

    @Override
    public List<Entity> getEntities() {
        return IEntityShulkerPet.super.getEntities();
    }

    @Override
    public StorageTagCompound asCompound() {
        StorageTagCompound object = pet.asCompound();
        object.setEnum("glow-color", getGlowColor());
        if (!isPetVisible()) object.setBoolean(VISIBLE.namespace(), !isPetVisible());

        if (!additional.isEmpty()) {
            StorageTagCompound additional = new StorageTagCompound();
            this.additional.forEach(additional::setTag);
            object.setTag("additional", additional);
        }

        return object;
    }

    @Override
    public void applyCompound(StorageTagCompound object) {
        if (object.hasKey("glow-color")) setGlowColor(object.getEnum("glow-color", ChatColor.class, ChatColor.WHITE));
        if (object.hasKey("invisible")) setPetVisible(!object.getBoolean("invisible"));
        if (object.hasKey(VISIBLE.namespace())) setPetVisible(object.getBoolean(VISIBLE.namespace()));
        if (object.hasKey(SILENT.namespace())) setSilent(object.getBoolean(SILENT.namespace()));
        if (object.hasKey("additional")) {
            StorageTagCompound additional = object.getCompoundTag("additional");
            additional.getKeySet().forEach(pluginKey -> this.additional.put(pluginKey, additional.getCompoundTag(pluginKey)));
        }
        pet.applyCompound(object);
    }

    @Override
    public double getPetScale() {
        return getAttribute(Attributes.SCALE).getValue();
    }

    @Override
    public void setPetScale(double scale) {
        getAttribute(Attributes.SCALE).setBaseValue(scale);
    }

    @Override
    public boolean isFullSize() {
        // Checks scale to see if its 1.0 (default size)
        return getPetScale() == 1.0;
    }

    @Override
    public boolean isBig() {
        return IEntityShulkerPet.super.isBig();
    }

    @Override
    public boolean isPetSilent() {
        return pet.isPetSilent();
    }

    @Override
    public void setPetSilent(boolean silent) {
        pet.setPetSilent(silent);
        setSilent(silent);
    }

    @Override
    public Optional<String> getPetName() {
        return Optional.empty();
    }

    @Override
    public void setPetName(String name) {
        pet.setPetName(name);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket(ServerEntity entitytrackerentry) {
        return VersionHelper.VERSION_TRANSLATOR.getAddEntityPacket(this, entitytrackerentry, EntitySelector.SHULKER, VersionHelper.getPosition(this));
    }

    @Override
    public boolean isBurning() {
        return getBukkitEntity().isVisualFire();
    }

    @Override
    public void setBurning(boolean var) {
        getBukkitEntity().setVisualFire(var);
    }


    /**
     * These methods prevent pets from being saved in the worlds
     */
    @Override
    public boolean saveAsPassenger(ValueOutput output) {
        return false;
    }

    @Override
    public boolean save(ValueOutput output) {// Calls e
        return false;
    }

    @Override
    public void load(ValueInput input) {
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return false;
    }

    protected boolean damageEntity0(DamageSource damagesource, float f) {
        return false;
    }

    // God damnit Spigot changing the method name...
    // See: https://tiny.bsdevelopment.org/spigot-changed-damage-method
    protected boolean actuallyHurt(DamageSource damagesource, float f) {
        return false;
    }

    // Method signature changed again
    // https://hub.spigotmc.org/stash/projects/SPIGOT/repos/craftbukkit/commits/764a541c5b5fd872ec3cacfc3d51d88e8599d569#nms-patches%2Fnet%2Fminecraft%2Fworld%2Fentity%2FEntityLiving.patch?t=872
    protected boolean actuallyHurt(DamageSource damageSource, float f, EntityDamageEvent event) {
        return false;
    }
}
