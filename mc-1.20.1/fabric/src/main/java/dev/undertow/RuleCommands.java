package dev.undertow;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.arguments.*;
import dev.undertow.DiveRules.Key;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.fabricmc.fabric.api.networking.v1.*;
import static net.minecraft.server.command.CommandManager.*;

/** Permission and persistence are always verified on the game server, even for GUI submissions. */
final class RuleCommands {
    private static boolean editable(ServerCommandSource s){
        return s.hasPermissionLevel(2) || (s.getEntity() instanceof ServerPlayerEntity p &&
                s.getServer().isHost(p.getGameProfile()));
    }
    private static int show(ServerCommandSource source){
        var rules=Station.of(source.getServer()).rules;
        if(!(source.getEntity() instanceof ServerPlayerEntity p)){
            for(Key k:DiveRules.KEYS)report(source,k,rules);
            return 1;
        }
        if(!ServerPlayNetworking.canSend(p,Undertow.SYNC)){Undertow.message(p,"client");return 0;}
        var buf=PacketByteBufs.create();
        buf.writeBytes(rules.screen(editable(source)));
        ServerPlayNetworking.send(p,Undertow.SYNC,buf);
        return 1;
    }
    private static int report(ServerCommandSource s,Key k,DiveRules rules){
        s.sendFeedback(()->Text.literal("Undertow / "+k.name()+" = "+k.format(rules.get(k))),false);
        return 1;
    }
    private static int change(ServerCommandSource s,Key k,int value){
        var world=Station.of(s.getServer());
        world.rules.set(k,value);
        world.markDirty();
        return report(s,k,world.rules);
    }
    private static int update(ServerCommandSource s,String before,String after){
        var world=Station.of(s.getServer());
        if(!world.rules.apply(before,after)){
            s.sendError(Text.translatable("undertow.stale"));
            return 0;
        }
        world.markDirty();
        s.sendFeedback(()->Text.translatable("undertow.applied"),true);
        return 1;
    }
    static LiteralArgumentBuilder<ServerCommandSource> tree(){
        var root=literal("config").executes(ctx->show(ctx.getSource()));
        for(Key k:DiveRules.KEYS){
            var node=literal(k.name()).executes(c->report(c.getSource(),k,Station.of(c.getSource().getServer()).rules));
            if(k.toggle()){
                node.then(argument("value",BoolArgumentType.bool()).requires(RuleCommands::editable)
                    .executes(c->change(c.getSource(),k,BoolArgumentType.getBool(c,"value")?1:0)));
            }else if(k==Key.reelRadius){
                node.then(argument("value",DoubleArgumentType.doubleArg(k.min/10d,k.max/10d)).requires(RuleCommands::editable)
                    .executes(c->change(c.getSource(),k,(int)Math.round(10*DoubleArgumentType.getDouble(c,"value")))));
            }else{
                node.then(argument("value",IntegerArgumentType.integer(k.min,k.max)).requires(RuleCommands::editable)
                    .executes(c->change(c.getSource(),k,IntegerArgumentType.getInteger(c,"value"))));
            }
            root.then(node);
        }
        var preset=literal("preset").requires(RuleCommands::editable);
        for(var p:DiveRules.Preset.values()){
            preset.then(literal(p.name()).executes(c->{
                var next=new DiveRules();
                next.preset(p);
                return update(c.getSource(),Station.of(c.getSource().getServer()).rules.token(),next.token());
            }));
        }
        return root.then(preset).then(literal("apply").requires(RuleCommands::editable)
            .then(argument("before",StringArgumentType.word()).then(argument("after",StringArgumentType.word())
            .executes(c->update(c.getSource(),StringArgumentType.getString(c,"before"),StringArgumentType.getString(c,"after"))))));
    }
}
