package net.fodoth.skina.goldenparadigm.gametest;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.impl.common.command.GPCalcCommand;
import net.fodoth.skina.goldenparadigm.impl.common.command.GPCalcEvaluator;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** {@code /gpcalc} 词法、递归下降求值与指令注册测试。 */
@GameTestHolder(GoldenParadigm.MODID)
@PrefixGameTestTemplate(false)
public final class GPCalcCommandGameTests {

    private GPCalcCommandGameTests() {
    }

    private static String key(String name) {
        return GPCalcEvaluator.ERROR_KEY_PREFIX + "." + name;
    }

    private static double value(String expression) {
        try {
            return GPCalcEvaluator.evaluate(expression);
        } catch (GPCalcEvaluator.CalcException error) {
            throw new AssertionError("unexpected failure for '" + expression + "': "
                    + error.messageKey());
        }
    }

    private static GPCalcEvaluator.CalcException error(String expression) {
        try {
            double result = GPCalcEvaluator.evaluate(expression);
            throw new AssertionError("expected error for '" + expression + "', got " + result);
        } catch (GPCalcEvaluator.CalcException error) {
            return error;
        }
    }

    private static void assertClose(GameTestHelper helper, String expression, double expected) {
        double actual = value(expression);
        helper.assertTrue(Math.abs(actual - expected) < 1.0e-9,
                expression + " should be " + expected + ", got " + actual);
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void precedenceAndAssociativity(GameTestHelper helper) {
        helper.assertTrue(value("1+2*3") == 7.0, "multiplication should bind tighter than +");
        helper.assertTrue(value("(1+2)*3") == 9.0, "parentheses should override precedence");
        helper.assertTrue(value("10-3-2") == 5.0, "subtraction should be left-associative");
        helper.assertTrue(value("8/4/2") == 1.0, "division should be left-associative");
        helper.assertTrue(value("-2*3") == -6.0, "unary minus should apply before *");
        helper.assertTrue(value("+2") == 2.0, "unary plus should be accepted");
        helper.assertTrue(value("1 + 2 * (3 - 1)") == 5.0, "whitespace should be ignored");
        helper.assertTrue(value("（1+2）*3") == 9.0, "full-width parentheses should work");
        helper.assertTrue(value("（1+2)*(3-1)") == 6.0, "mixed parentheses should work");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void powerAndUnaryMinus(GameTestHelper helper) {
        helper.assertTrue(value("-2^2") == -4.0, "-2^2 should be -(2^2) = -4");
        helper.assertTrue(value("(-2)^2") == 4.0, "(-2)^2 should be 4");
        helper.assertTrue(value("（-2）^2") == 4.0, "full-width (-2)^2 should be 4");
        helper.assertTrue(value("2^3^2") == 512.0, "power should be right-associative");
        helper.assertTrue(value("2^-3") == 0.125, "power should accept a unary exponent");
        helper.assertTrue(value("4^0.5") == 2.0, "fractional exponent should work");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void functionsAndNumberFormats(GameTestHelper helper) {
        assertClose(helper, "log(1000)", 3.0);
        assertClose(helper, "log(10)", 1.0);
        assertClose(helper, "log10(1000)", 3.0);
        assertClose(helper, "ln(exp(1))", 1.0);
        assertClose(helper, "ln(exp(2))", 2.0);
        assertClose(helper, "exp(ln(2))", 2.0);
        assertClose(helper, "exp(0)", 1.0);
        assertClose(helper, "log（100）", 2.0);
        assertClose(helper, "ln（exp（1））", 1.0);
        helper.assertTrue(value("1.5*2") == 3.0, "decimal numbers should work");
        helper.assertTrue(value(".5+0.5") == 1.0, "leading-dot decimals should work");
        helper.assertTrue(value("3.25-0.25") == 3.0, "decimal subtraction should work");
        helper.assertTrue(GPCalcEvaluator.format(4.0).equals("4"),
                "integral results use integer text");
        helper.assertTrue(GPCalcEvaluator.format(1.5).equals("1.5"),
                "fractional results keep decimals");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void suffixesAndThousandsSeparators(GameTestHelper helper) {
        helper.assertTrue(value("1k") == 1000.0, "k suffix should be 1e3");
        helper.assertTrue(value("1.5k") == 1500.0, "decimal before suffix should work");
        helper.assertTrue(value("2M") == 2_000_000.0, "M suffix should be 1e6");
        helper.assertTrue(value("1G") == 1_000_000_000.0, "G suffix should be 1e9");
        helper.assertTrue(value("1T") == 1.0e12, "T suffix should be 1e12");
        helper.assertTrue(value("1P") == 1.0e15, "P suffix should be 1e15");
        helper.assertTrue(value("1E") == 1.0e18, "E suffix should be 1e18");
        helper.assertTrue(value("1Z") == 1.0e21, "Z suffix should be 1e21");
        helper.assertTrue(value("1Y") == 1.0e24, "Y suffix should be 1e24");
        helper.assertTrue(value("1m") == 1.0e6, "suffixes should be case-insensitive");
        helper.assertTrue(value("1.5 k") == 1500.0, "space before suffix should work");
        helper.assertTrue(value("-2k") == -2000.0, "unary minus should apply to suffix");
        helper.assertTrue(value("1,000") == 1000.0, "thousands separator should be accepted");
        helper.assertTrue(value("1,234,567.5") == 1234567.5,
                "grouped integer with decimal should work");
        helper.assertTrue(value("1,000k") == 1_000_000.0,
                "thousands separator should combine with suffix");
        helper.assertTrue(value("1,000/1k") == 1.0,
                "grouped and suffixed numbers should combine with operators");

        GPCalcEvaluator.CalcException badGrouping = error("1,23");
        helper.assertTrue(badGrouping.position() == 1
                        && badGrouping.messageKey().equals(key("invalid_number"))
                        && badGrouping.args().length == 1
                        && "1,23".equals(badGrouping.args()[0]),
                "invalid digit grouping should report invalid_number at position 1");
        GPCalcEvaluator.CalcException hugeSuffix = error("1Y^100");
        helper.assertTrue(hugeSuffix.messageKey().equals(key("non_finite")),
                "suffix overflow should report non_finite");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void errorsCarryPosition(GameTestHelper helper) {
        GPCalcEvaluator.CalcException divide = error("10/(5-5)");
        helper.assertTrue(divide.position() == 3
                        && divide.messageKey().equals(key("division_by_zero")),
                "division by zero should report '/' position 3, got "
                        + divide.messageKey() + " @" + divide.position());

        GPCalcEvaluator.CalcException log = error("log(0)");
        helper.assertTrue(log.position() == 1
                        && log.messageKey().equals(key("log_argument")),
                "log(0) should report function position 1, got " + log.messageKey());

        GPCalcEvaluator.CalcException log10 = error("log10(-1)");
        helper.assertTrue(log10.position() == 1
                        && log10.messageKey().equals(key("log10_argument")),
                "log10(-1) should report function position 1, got " + log10.messageKey());

        GPCalcEvaluator.CalcException ln = error("ln(0)");
        helper.assertTrue(ln.position() == 1
                        && ln.messageKey().equals(key("ln_argument")),
                "ln(0) should report function position 1, got " + ln.messageKey());

        GPCalcEvaluator.CalcException illegal = error("1+$");
        helper.assertTrue(illegal.position() == 3
                        && illegal.messageKey().equals(key("illegal_character"))
                        && "$".equals(illegal.args()[0]),
                "illegal character should report position 3, got " + illegal.messageKey());

        GPCalcEvaluator.CalcException missingClose = error("(1+2");
        helper.assertTrue(missingClose.position() == 5
                        && missingClose.messageKey().equals(key("missing_closing_paren")),
                "missing ')' should report end position 5, got " + missingClose.messageKey());

        GPCalcEvaluator.CalcException extraClose = error("1+2)");
        helper.assertTrue(extraClose.position() == 4
                        && extraClose.messageKey().equals(key("unmatched_rparen")),
                "unmatched ')' should report position 4, got " + extraClose.messageKey());

        GPCalcEvaluator.CalcException extraChineseClose = error("1+2）");
        helper.assertTrue(extraChineseClose.position() == 4
                        && extraChineseClose.messageKey().equals(key("unmatched_rparen")),
                "unmatched '）' should report position 4, got "
                        + extraChineseClose.messageKey());

        GPCalcEvaluator.CalcException unknown = error("foo(1)");
        helper.assertTrue(unknown.position() == 1
                        && unknown.messageKey().equals(key("unknown_function"))
                        && "foo".equals(unknown.args()[0]),
                "unknown function should report position 1, got " + unknown.messageKey());

        GPCalcEvaluator.CalcException overflow = error("2^10000");
        helper.assertTrue(overflow.position() == 2
                        && overflow.messageKey().equals(key("non_finite")),
                "overflowing power should report '^' position 2, got "
                        + overflow.messageKey());

        GPCalcEvaluator.CalcException expOverflow = error("exp(1000)");
        helper.assertTrue(expOverflow.position() == 1
                        && expOverflow.messageKey().equals(key("non_finite")),
                "overflowing exp should report function position 1, got "
                        + expOverflow.messageKey());
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void errorMessagesUseTranslationKeys(GameTestHelper helper) {
        GPCalcEvaluator.CalcException divide = error("10/(5-5)");
        Component divideMessage = GPCalcCommand.errorMessage(divide);
        String divideJson = Component.Serializer.toJson(
                divideMessage, helper.getLevel().registryAccess());
        helper.assertTrue(divideJson.contains("\"" + GPCalcEvaluator.ERROR_KEY_PREFIX + "\""),
                "error wrapper should be a translatable component, got " + divideJson);
        helper.assertTrue(divideJson.contains("\"" + key("division_by_zero") + "\""),
                "error reason should be a translatable component, got " + divideJson);

        Component illegalMessage = GPCalcCommand.errorMessage(error("1+$"));
        String illegalJson = Component.Serializer.toJson(
                illegalMessage, helper.getLevel().registryAccess());
        helper.assertTrue(illegalJson.contains("\"" + key("illegal_character") + "\"")
                        && illegalJson.contains("$"),
                "localized error should keep translation arguments, got " + illegalJson);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void lengthLimitIs256(GameTestHelper helper) {
        String atLimit = "1" + " ".repeat(253) + "+1";
        String overLimit = "1" + " ".repeat(254) + "+1";
        helper.assertTrue(atLimit.length() == 256 && overLimit.length() == 257,
                "test expressions should be exactly 256 and 257 characters");
        helper.assertTrue(value(atLimit) == 2.0, "a 256-char expression should evaluate");
        GPCalcEvaluator.CalcException tooLong = error(overLimit);
        helper.assertTrue(tooLong.position() == 257
                        && tooLong.messageKey().equals(key("expression_too_long")),
                "len > 256 should report position 257, got " + tooLong.messageKey());
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void commandRegisteredAndExecutes(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        var gpcalc = server.getCommands().getDispatcher().getRoot().getChild("gpcalc");
        helper.assertTrue(gpcalc != null, "/gpcalc should be registered");
        var expression = gpcalc.getChild("expression");
        helper.assertTrue(expression != null, "/gpcalc should take an expression argument");
        helper.assertTrue(expression.getCommand() != null,
                "/gpcalc <expression> should have an execute handler");

        CommandSourceStack source = server.createCommandSourceStack().withPermission(0);
        helper.assertTrue(run(server, source, "gpcalc 1+2*3") == 1,
                "any player without permissions should use /gpcalc");
        helper.assertTrue(run(server, source, "gpcalc -2^2") == 1,
                "/gpcalc should handle unary minus and power");
        helper.assertTrue(run(server, source, "gpcalc 1,000 + 1k") == 1,
                "/gpcalc should accept thousands separators and suffixes");
        helper.assertTrue(run(server, source, "gpcalc 1/0") == 0,
                "failing /gpcalc should return 0 without crashing");
        helper.assertTrue(run(server, source, "gpcalc log(0)") == 0,
                "/gpcalc log(0) should report an error without crashing");
        helper.succeed();
    }

    private static int run(MinecraftServer server, CommandSourceStack source, String command) {
        try {
            return server.getCommands().getDispatcher().execute(command, source);
        } catch (CommandSyntaxException error) {
            throw new AssertionError("command '" + command + "' failed to parse", error);
        }
    }
}
