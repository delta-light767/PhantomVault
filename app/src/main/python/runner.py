"""CODING PLUS execution helper.

The app captures stdout/stderr for its console. This is not a sandbox:
executed code has the app process permissions and should only be code the
device owner trusts.
"""
import contextlib
import io
import traceback


def run_code(source):
    stdout = io.StringIO()
    stderr = io.StringIO()
    namespace = {"__name__": "__main__"}

    try:
        compiled = compile(source, "<coding-plus>", "exec")
        with contextlib.redirect_stdout(stdout), contextlib.redirect_stderr(stderr):
            exec(compiled, namespace, namespace)
    except BaseException:
        traceback.print_exc(file=stderr)

    out = stdout.getvalue()
    err = stderr.getvalue()
    if out and err:
        return out + ("\n" if not out.endswith("\n") else "") + err
    if err:
        return err
    if out:
        return out
    return "Process finished with exit code 0"
