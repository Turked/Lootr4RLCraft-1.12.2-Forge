// Run through verifyDeployment. Child JVMs halt at actual installer progress boundaries.
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

File root = new File(args[0]).canonicalFile
File candidate = new File(args[1]).canonicalFile
String version = args[2]
File area = new File(args[3]).canonicalFile
def binding = new Binding([ext: [:]])
new GroovyShell(binding).evaluate(new File(root, 'gradle/deployment.gradle'))
def install = binding.ext.installLootrJar
if (args.length == 5) {
    String mode = args[4]
    install(candidate, version, area) { message ->
        println message
        if (message.startsWith(mode + ' ')) Runtime.runtime.halt(73)
        if (mode == 'collision' && message.startsWith('Activated ')) {
            // A real destination collision appears after the originals were backed up.
            new File(area, 'mods/' + candidate.name).mkdir()
        }
    }
    return
}

File run = Files.createTempDirectory(area.toPath(), 'deployment-').toFile()
def digest = { File f -> MessageDigest.getInstance('SHA-256').digest(f.bytes).encodeHex().toString() }
String newHash = digest(candidate)
File older = new File(run, 'Lootr4RLCraft-0.1.0-dev.jar')
if (args.length == 6) {
    Files.copy(new File(args[5]).toPath(), older.toPath())
} else {
    new ZipOutputStream(new FileOutputStream(older)).withCloseable { zip ->
        zip.putNextEntry(new ZipEntry('mcmod.info'))
        zip.write('[{"modid":"lootr4rlcraft","version":"0.1.0-dev"}]'.getBytes('UTF-8'))
        zip.closeEntry()
    }
}
String oldHash = digest(older)
assert newHash != oldHash
File summary = new File(run, 'results.log')
def record = { String line -> println line; summary.append(line + '\n', 'UTF-8') }
record("Candidate ${version} SHA-256 ${newHash}; prior SHA-256 ${oldHash}")
def setup = { String name ->
    File profile = new File(run, name)
    File mods = new File(profile, 'mods')
    assert mods.mkdirs()
    Files.copy(older.toPath(), new File(mods, older.name).toPath())
    new File(mods, 'unrelated.jar').text = 'unrelated fixture'
    profile
}
def worker = { File profile, String mode ->
    def java = new File(System.getProperty('java.home'), 'bin/java').path
    def cmd = [java, '-cp', System.getProperty('java.class.path'), 'groovy.ui.GroovyMain',
        new File(root, 'qa/VerifyDeployment.groovy').path, root.path, candidate.path, version, profile.path, mode]
    new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(new File(profile, mode + '.log')).start().waitFor()
}
def active = { File profile ->
    new File(profile, 'mods').listFiles().findAll { it.isFile() && it.name.startsWith('Lootr4RLCraft-') }
}
def checkBackup = { File profile, File original ->
    def backups = new File(profile, 'lootr4rlcraft-backups').listFiles().findAll { it.isDirectory() }
    assert backups.any { dir ->
        File saved = new File(dir, original.name)
        saved.isFile() && digest(saved) == digest(original)
    }
}
['Staged', 'Backed', 'Activated'].each { phase ->
    File profile = setup(phase)
    assert worker(profile, phase) == 73
    def installed = active(profile)
    assert installed.size() == 1 && installed[0].name == older.name
    assert digest(installed[0]) == (phase == 'Activated' ? newHash : oldHash)
    if (phase != 'Staged') checkBackup(profile, older)
    assert worker(profile, 'resume') == 0
    installed = active(profile)
    assert installed.size() == 1 && installed[0].name == candidate.name && digest(installed[0]) == newHash
    checkBackup(profile, older)
    assert new File(profile, 'mods/unrelated.jar').text == 'unrelated fixture'
    record("PASS hard JVM stop at ${phase}, one intact active JAR, successful retry and byte-exact backup")
}
File rollback = setup('rollback')
File duplicate = new File(rollback, 'mods/Lootr4RLCraft-older.jar')
Files.copy(older.toPath(), duplicate.toPath())
assert worker(rollback, 'collision') != 0
assert new File(rollback, 'collision.log').text.contains('Destination is occupied')
assert active(rollback)*.name.sort() == [older.name, duplicate.name].sort()
assert active(rollback).every { digest(it) == oldHash }
assert new File(rollback, 'mods/' + candidate.name).isDirectory()
checkBackup(rollback, older)
assert new File(rollback, 'mods/unrelated.jar').text == 'unrelated fixture'
record('PASS failed final rename restored both original filenames and bytes while preserving the obstruction')
File same = setup('same-filename')
Files.move(new File(same, 'mods/' + older.name).toPath(), new File(same, 'mods/' + candidate.name).toPath())
assert worker(same, 'Activated') == 73
assert active(same).size() == 1 && digest(active(same)[0]) == newHash
assert worker(same, 'resume') == 0 && new File(same, 'resume.log').text.contains('Already installed')
assert new File(same, 'lootr4rlcraft-backups').listFiles().any { dir ->
    File saved = new File(dir, candidate.name)
    saved.isFile() && digest(saved) == oldHash
}
record('PASS same-name atomic upgrade, original digest in backup, idempotent retry')
File locked = setup('concurrent')
File lockDir = new File(locked, 'lootr4rlcraft-backups')
assert lockDir.mkdir()
new RandomAccessFile(new File(lockDir, 'deploy.lock'), 'rw').withCloseable { handle ->
    def lock = handle.channel.lock()
    try {
        assert worker(locked, 'busy') != 0
        assert new File(locked, 'busy.log').text.contains('installation is in progress')
    } finally { lock.release() }
}
assert active(locked).size() == 1 && digest(active(locked)[0]) == oldHash
record('PASS concurrent installation refused before modifying the existing JAR')
File unknown = setup('unrecognized')
File foreign = new File(unknown, 'mods/Lootr4RLCraft-foreign.jar')
foreign.text = 'unrelated colliding file'
assert worker(unknown, 'invalid') != 0
assert foreign.text == 'unrelated colliding file' && digest(new File(unknown, 'mods/' + older.name)) == oldHash
record('PASS unrelated matching filename refused before changing either original')
println "Deployment logs: ${run}"
