package com.friday.assistant.commands

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FridayCommandProcessorTest {
    private val processor = FridayCommandProcessor()

    @Test fun timeCommandIsLocal() {
        val result = processor.process("Friday time kya hua")
        assertTrue(result.handledLocally)
        assertTrue(result.text.contains("baj rahe hain"))
    }

    @Test fun timerIsNotCapturedByTimeCommand() {
        val result = processor.process("Friday 5 minute ka timer")
        assertTrue(result.action is FridayAction.Timer)
        assertEquals(300, (result.action as FridayAction.Timer).seconds)
    }

    @Test fun hindiTimerCommandProducesSeconds() {
        val result = processor.process("5 मिनट का टाइमर")
        assertTrue(result.action is FridayAction.Timer)
        assertEquals(300, (result.action as FridayAction.Timer).seconds)
    }

    @Test fun timerCommandRejectsOutOfRangeDuration() {
        val result = processor.process("99999 minutes ka timer")
        assertFalse(result.handledLocally)
    }

    @Test fun alarmCommandUsesOnlyTimeNotUnrelatedNumber() {
        val result = processor.process("alarm 7:30 pm")
        assertTrue(result.action is FridayAction.Alarm)
        val alarm = result.action as FridayAction.Alarm
        assertEquals(19, alarm.hour)
        assertEquals(30, alarm.minute)
    }

    @Test fun relativeAlarmDoesNotBecomeFiveAm() {
        val result = processor.process("alarm after 5 minutes")
        assertTrue(result.action is FridayAction.AlarmAfter)
        assertEquals(300, (result.action as FridayAction.AlarmAfter).seconds)
    }

    @Test fun hindiRelativeAlarmIsRecognized() {
        val result = processor.process("अलार्म 10 मिनट बाद")
        assertTrue(result.action is FridayAction.AlarmAfter)
        assertEquals(600, (result.action as FridayAction.AlarmAfter).seconds)
    }

    @Test fun flashlightNaturalSpacingIsLocal() {
        val result = processor.process("Friday flash light on kar do")
        assertTrue(result.handledLocally)
        assertEquals(FridayAction.FlashlightOn, result.action)
    }

    @Test fun youtubeSearchCreatesSearchAction() {
        val result = processor.process("Friday YouTube par search Arijit Singh songs karo")
        assertTrue(result.handledLocally)
        assertEquals(FridayAction.YouTubeSearch("arijit singh songs"), result.action)
    }

    @Test fun youtubeOpenStillOpensApp() {
        val result = processor.process("Friday YouTube kholo")
        assertTrue(result.handledLocally)
        assertEquals(FridayAction.YouTube, result.action)
    }

    @Test fun naturalPhotoCommandRoutesToCamera() {
        val result = processor.process("Friday photo le lo")
        assertTrue(result.handledLocally)
        assertEquals(FridayAction.Camera, result.action)
    }

    @Test fun calculatorIsLocal() {
        val result = processor.process("Friday calculator kholo")
        assertTrue(result.handledLocally)
        assertEquals(FridayAction.Calculator, result.action)
    }

    @Test fun naturalHinglishWhatsAppMessageRequiresConfirmation() {
        val result = processor.process("Rahul ko WhatsApp par message karo ki main 10 minute late hoon")
        assertTrue(result.handledLocally)
        assertTrue(result.needsConfirmation)
        assertTrue(result.action is FridayAction.AccessibilityCommand)
        assertTrue((result.action as FridayAction.AccessibilityCommand).command.startsWith("whatsapp_message|Rahul|"))
    }

    @Test fun callCommandRequiresConfirmationAndOpensDialerAction() {
        val result = processor.process("call Rahul")
        assertTrue(result.needsConfirmation)
        assertTrue(result.action is FridayAction.DialContact)
        assertEquals("rahul", (result.action as FridayAction.DialContact).name)
    }

    @Test fun incompleteCallCommandDoesNotInventContact() {
        val result = processor.process("call karo")
        assertFalse(result.handledLocally)
    }

    @Test fun naturalHindiCallCommandRequiresConfirmation() {
        val result = processor.process("Friday mummy ko call karo")
        assertTrue(result.needsConfirmation)
        assertTrue(result.action is FridayAction.DialContact)
        assertEquals("mummy", (result.action as FridayAction.DialContact).name)
    }

    @Test fun smsCommandRequiresConfirmationAndKeepsMessage() {
        val result = processor.process("message karo to Rahul ki main 10 minute late hoon")
        assertTrue(result.needsConfirmation)
        assertTrue(result.action is FridayAction.SmsContact)
        val sms = result.action as FridayAction.SmsContact
        assertEquals("Rahul", sms.name)
        assertEquals("main 10 minute late hoon", sms.message)
    }

    @Test fun naturalHindiSmsCommandRequiresConfirmationAndKeepsMessage() {
        val result = processor.process("Friday Rahul ko message karo ki main 10 minute late hoon")
        assertTrue(result.needsConfirmation)
        assertTrue(result.action is FridayAction.SmsContact)
        val sms = result.action as FridayAction.SmsContact
        assertEquals("Rahul", sms.name)
        assertEquals("main 10 minute late hoon", sms.message)
    }

    @Test fun sendMessageNaturalFormRequiresConfirmation() {
        val result = processor.process("send a message to Rahul that I am late")
        assertTrue(result.needsConfirmation)
        assertTrue(result.action is FridayAction.SmsContact)
        val sms = result.action as FridayAction.SmsContact
        assertEquals("Rahul", sms.name)
        assertEquals("I am late", sms.message)
    }

    @Test fun unicodeSmsContactNameIsPreserved() {
        val result = processor.process("राहुल को message करो कि मैं 10 minute late hoon")
        assertTrue(result.needsConfirmation)
        assertTrue(result.action is FridayAction.SmsContact)
        val sms = result.action as FridayAction.SmsContact
        assertEquals("राहुल", sms.name)
        assertEquals("मैं 10 minute late hoon", sms.message)
    }

    @Test fun accessibilityHomeCommandIsLocalAndGated() {
        val result = processor.process("Friday go home")
        assertTrue(result.handledLocally)
        assertFalse(result.needsConfirmation)
        assertEquals(FridayAction.AccessibilityCommand("home"), result.action)
    }

    @Test fun accessibilityClickCommandIsGated() {
        val result = processor.process("click Send")
        assertTrue(result.handledLocally)
        assertFalse(result.needsConfirmation)
        assertEquals(FridayAction.AccessibilityCommand("click send"), result.action)
    }

    @Test fun accessibilityTapCommandIsGated() {
        val result = processor.process("tap 100 200")
        assertTrue(result.handledLocally)
        assertFalse(result.needsConfirmation)
        assertEquals(FridayAction.AccessibilityCommand("tap 100 200"), result.action)
    }

    @Test fun alarmAndSmsBecomeOneOrderedPlan() {
        val result = processor.process("alarm after 5 minutes aur Rahul ko message karo ki main late hoon")
        assertTrue(result.handledLocally)
        assertTrue(result.needsConfirmation)
        assertTrue(result.action is FridayAction.Sequence)
        val actions = (result.action as FridayAction.Sequence).actions
        assertEquals(2, actions.size)
        assertTrue(actions[0] is FridayAction.AlarmAfter)
        assertTrue(actions[1] is FridayAction.SmsContact)
    }

    @Test fun emergencyCommandRequiresConfirmation() {
        val result = processor.process("Friday call 112")
        assertTrue(result.handledLocally)
        assertTrue(result.needsConfirmation)
        assertTrue(result.action is FridayAction.EmergencySos)
    }

    @Test fun emergencyAliasesAreExplicitOnly() {
        assertTrue(processor.process("sos").action is FridayAction.EmergencySos)
        assertTrue(processor.process("emergency help").action is FridayAction.EmergencySos)
        assertFalse(processor.process("tell me about emergency procedures").handledLocally)
    }

    @Test fun compoundParserDoesNotSplitUnknownNaturalLanguage() {
        val result = processor.process("tell me something about alarm and messages")
        assertFalse(result.handledLocally)
    }

    @Test fun scrollCommandsAreLocalAndGated() {
        val up = processor.process("scroll up")
        assertEquals(FridayAction.AccessibilityCommand("scroll up"), up.action)
        assertFalse(up.needsConfirmation)

        val down = processor.process("scroll down")
        assertEquals(FridayAction.AccessibilityCommand("scroll down"), down.action)
        assertFalse(down.needsConfirmation)
    }

    @Test fun typeTextCommandIsLocalAndGated() {
        val result = processor.process("type hello boss")
        assertEquals(FridayAction.AccessibilityCommand("type hello boss"), result.action)
        assertFalse(result.needsConfirmation)
    }

    @Test fun unknownTaskHandsOffToAi() {
        val result = processor.process("Germany shift hone ke options research karke batao")
        assertTrue(!result.handledLocally)
    }
    @Test fun relativeWakeMeAlarmIsRecognized() {
        val result = processor.process("wake me in 20 minutes")
        assertTrue(result.action is FridayAction.AlarmAfter)
        assertEquals(1200, (result.action as FridayAction.AlarmAfter).seconds)
    }

    @Test fun brightnessPercentIsParsed() {
        val result = processor.process("brightness 50 percent")
        assertTrue(result.handledLocally)
        assertEquals(FridayAction.BrightnessSet(50), result.action)
    }

    @Test fun wifiOnIsParsed() {
        val result = processor.process("turn wifi on")
        assertTrue(result.handledLocally)
        assertEquals(FridayAction.Wifi(true), result.action)
    }

    @Test fun mobileDataOffIsParsed() {
        val result = processor.process("mobile data off")
        assertTrue(result.handledLocally)
        assertEquals(FridayAction.MobileData(false), result.action)
    }

    @Test fun mediaNextIsParsed() {
        val result = processor.process("next song")
        assertTrue(result.handledLocally)
        assertEquals(FridayAction.MediaNext, result.action)
    }


    @Test fun wifiConnectionPhraseDoesNotAccidentallyTurnWifiOn() {
        val result = processor.process("wifi connection status batao")
        assertFalse(result.action is FridayAction.Wifi)
    }

    @Test fun powerSavingOnIsParsed() {
        val result = processor.process("battery saver on")
        assertTrue(result.action is FridayAction.PowerSaving)
        assertEquals(true, (result.action as FridayAction.PowerSaving).enabled)
    }

    @Test fun newsCommandUsesKeylessRssAction() {
        val result = processor.process("Friday news about India")
        assertTrue(result.handledLocally)
        assertEquals(FridayAction.News("india"), result.action)
    }

    @Test fun moodCommandUsesLocalKeylessAnalyzer() {
        val result = processor.process("Friday analyze my mood")
        assertTrue(result.handledLocally)
        assertEquals(FridayAction.AnalyzeMood("analyze my mood"), result.action)
    }

    @Test fun weatherTomorrowIsLocal() {
        val result = processor.process("weather in Delhi tomorrow")
        assertTrue(result.action is FridayAction.Weather)
        assertEquals(java.time.LocalDate.now().plusDays(1).toString(), (result.action as FridayAction.Weather).dateIso)
        assertEquals("delhi", (result.action as FridayAction.Weather).location)
    }

}
