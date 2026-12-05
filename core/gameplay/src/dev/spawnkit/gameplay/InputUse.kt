package dev.spawnkit.gameplay

import dev.spawnkit.editing.SceneDoc
import dev.spawnkit.program.Expr
import dev.spawnkit.program.Stmt
import dev.spawnkit.program.TextValue

/**
 * Which standard actions a scene plays with, so players show only the on-screen controls it needs: none on a title
 * screen or in a game played by tapping, Left, Right and Jump for a side-view hero, and so on.
 */
public object InputUse {
    /**
     * The standard actions (see [StandardActions]) that [scene] reads: those its objects' [Controls] respond to, plus
     * every key its rules test with "Holding a key" or "Pressing a key", in blocks or in code. `null` when a rule names
     * its key only while playing, so the player cannot tell and shows every control.
     */
    public fun actions(scene: SceneDoc): Set<String>? {
        val used = mutableSetOf<String>()
        val ladders = scene.objects.any { it.component(CLIMBABLE) != null }
        for (obj in scene.objects) {
            obj.component(CONTROLS)?.let { controls ->
                when (controls.values["style"] as? String ?: "side") {
                    "side" -> used += listOf(LEFT, RIGHT, JUMP) + if (ladders) listOf(UP, DOWN) else emptyList()
                    else -> used += listOf(LEFT, RIGHT, UP, DOWN)
                }
            }
            for (handler in obj.rules) {
                if (!handler.body.all { reads(it, used) }) return null
            }
        }
        return used
    }

    /** Adds the keys [statement] reads to [used]; `false` when one is named by something other than its text. */
    private fun reads(
        statement: Stmt,
        used: MutableSet<String>,
    ): Boolean {
        fun all(vararg parts: Expr?) = parts.all { it == null || reads(it, used) }

        fun body(statements: List<Stmt>) = statements.all { reads(it, used) }
        return when (statement) {
            is Stmt.Declare -> all(statement.value)
            is Stmt.Assign -> all(statement.value)
            is Stmt.SetState -> all(statement.value)
            is Stmt.SetProperty -> all(statement.entity, statement.value)
            is Stmt.If -> all(statement.condition) && body(statement.then) && body(statement.otherwise)
            is Stmt.While -> all(statement.condition) && body(statement.body)
            is Stmt.ForEach -> all(statement.list) && body(statement.body)
            is Stmt.Return -> all(statement.value)
            is Stmt.Evaluate -> all(statement.expr)
            is Stmt.Emit -> all(statement.payload)
            is Stmt.Wait -> all(statement.ticks)
            is Stmt.Destroy -> all(statement.entity)
            is Stmt.RequestEffect -> all(statement.payload)
        }
    }

    private fun reads(
        expr: Expr,
        used: MutableSet<String>,
    ): Boolean {
        fun all(vararg parts: Expr) = parts.all { reads(it, used) }
        return when (expr) {
            is Expr.CallHost -> {
                // An input axis is not a button: the player cannot tell which controls drive it.
                if (expr.function == "axis") return false
                if (expr.function in INPUT_CALLS) {
                    val key = ((expr.arguments.singleOrNull() as? Expr.Literal)?.value as? TextValue)?.value ?: return false
                    used += key
                }
                expr.arguments.all { reads(it, used) }
            }

            is Expr.Call -> {
                expr.arguments.all { reads(it, used) }
            }

            is Expr.Binary -> {
                all(expr.left, expr.right)
            }

            is Expr.Not -> {
                all(expr.operand)
            }

            is Expr.Negate -> {
                all(expr.operand)
            }

            is Expr.GetProperty -> {
                all(expr.entity)
            }

            is Expr.ListOf -> {
                expr.items.all { reads(it, used) }
            }

            is Expr.Append -> {
                all(expr.list, expr.item)
            }

            is Expr.Size -> {
                all(expr.list)
            }

            is Expr.At -> {
                all(expr.list, expr.index)
            }

            is Expr.Literal, is Expr.Variable, is Expr.GetState, is Expr.Query, is Expr.Self -> {
                true
            }
        }
    }

    private const val CONTROLS = "gameplay:controls"
    private const val CLIMBABLE = "gameplay:climbable"
    private val INPUT_CALLS = setOf("isDown", "wasPressed", "wasReleased")
    private val LEFT = StandardActions.LEFT
    private val RIGHT = StandardActions.RIGHT
    private val UP = StandardActions.UP
    private val DOWN = StandardActions.DOWN
    private val JUMP = StandardActions.JUMP
}
