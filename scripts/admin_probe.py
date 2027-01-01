# Temporary: only the admin app part of emulator_test.py.
import ast

source = open("scripts/emulator_test.py").read()
head, admin = source.split("# The admin app:", 1)
keep = [n for n in ast.parse(head).body
        if isinstance(n, (ast.Import, ast.ImportFrom, ast.FunctionDef, ast.ClassDef, ast.Assign))]
names = {"report": [], "problems": [], "known": []}
for node in keep:
    try:
        exec(compile(ast.Module([node], []), "helpers", "exec"), names)
    except NameError as e:
        print("skipped", e)
names.update(report=[], problems=[], known=[])
exec("import os; os.makedirs('shots', exist_ok=True)", names)
names["shell"]("settings put global hide_error_dialogs 1")
for s in ["window_animation_scale", "transition_animation_scale", "animator_duration_scale"]:
    names["shell"](f"settings put global {s} 0")
names["adb"]("install", "-r", "app/build/outputs/apk/debug/app-debug.apk")
exec(compile("#" + admin, "admin", "exec"), names)
