package net.fodoth.skina.goldenparadigm.impl.common.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/** {@code /gpcalc <expression>} 指令。 */
public final class GPCalcCommand {

    private GPCalcCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("gpcalc")
                .requires(source -> true)
                .then(Commands.argument("expression", StringArgumentType.greedyString())
                        .executes(GPCalcCommand::execute)));
    }

    private static int execute(CommandContext<CommandSourceStack> context) {
        String expression = StringArgumentType.getString(context, "expression");
        try {
            double value = GPCalcEvaluator.evaluate(expression);
            context.getSource().sendSuccess(
                    () -> Component.literal(GPCalcEvaluator.format(value)), false);
            return 1;
        } catch (GPCalcEvaluator.CalcException error) {
            context.getSource().sendFailure(errorMessage(error));
            return 0;
        }
    }

    /** 把求值错误包装成可翻译的聊天组件。 */
    public static Component errorMessage(GPCalcEvaluator.CalcException error) {
        Object[] args = error.args();
        Component reason = args.length == 0
                ? Component.translatable(error.messageKey())
                : Component.translatable(error.messageKey(), args);
        return Component.translatable(
                GPCalcEvaluator.ERROR_KEY_PREFIX, error.position(), reason);
    }
}
