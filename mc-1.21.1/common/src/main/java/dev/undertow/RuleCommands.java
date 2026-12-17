package dev.undertow;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.arguments.*;
import dev.undertow.DiveRules.Key;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import static net.minecraft.commands.Commands.*;

/** Permission and persistence are always verified on the game server, even for GUI submissions. */
final class RuleCommands {
    private static boolean editable(CommandSourceStack s){
        return s.hasPermission(2) || (s.getEntity() instanceof ServerPlayer p &&
                s.getServer().isSingleplayerOwner(p.getGameProfile()));
    }
    private static int show(CommandSourceStack source){
        var rules=Station.of(source.getServer()).rules;
        if(!(source.getEntity() instanceof ServerPlayer p)){
            for(Key k:DiveRules.KEYS)report(source,k,rules);
            return 1;
        }
        if(!Undertow.canSend.test(p)){Undertow.message(p,"client");return 0;}
        Undertow.send.accept(p,new DivePacket(rules.screen(editable(source))));
        return 1;
    }
    private static int report(CommandSourceStack s,Key k,DiveRules rules){
        s.sendSuccess(()->Component.literal("Undertow / "+k.name()+" = "+k.format(rules.get(k))),false);
        return 1;
    }
    private static int change(CommandSourceStack s,Key k,int value){
        var world=Station.of(s.getServer());
        world.rules.set(k,value);
        world.setDirty();
        return report(s,k,world.rules);
    }
    private static int update(CommandSourceStack s,String before,String after){
        var world=Station.of(s.getServer());
        if(!world.rules.apply(before,after)){
            s.sendFailure(Component.translatable("undertow.stale"));
            return 0;
        }
        world.setDirty();
        s.sendSuccess(()->Component.translatable("undertow.applied"),true);
        return 1;
    }
    static LiteralArgumentBuilder<CommandSourceStack> tree(){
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
