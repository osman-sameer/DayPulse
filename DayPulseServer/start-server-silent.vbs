Set shell = CreateObject("WScript.Shell")
Set fso = CreateObject("Scripting.FileSystemObject")

serverDir = fso.GetParentFolderName(WScript.ScriptFullName)
shell.CurrentDirectory = serverDir

nodeExe = "C:\Program Files\nodejs\node.exe"
If Not fso.FileExists(nodeExe) Then
    nodeExe = "node"
End If

' Launch Node.js completely hidden (windowStyle = 0, wait = False)
cmd = """" & nodeExe & """ """ & serverDir & "\server.js"""
shell.Run cmd, 0, False
