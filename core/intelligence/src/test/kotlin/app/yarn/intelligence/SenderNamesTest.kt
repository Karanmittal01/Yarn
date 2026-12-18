package app.yarn.intelligence

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test

class SenderNamesTest {
    @Test fun namesSendersFromARealInbox() {
        val expected = mapOf(
            "VM-TRAIND-G" to "TRAI", "JD-SWGTNG-S" to "Swiggy Toing", "AX-XPBEES-S" to "XpressBees", "VM-SLCBNK-S" to "slice",
            "JD-PHEASY-S" to "PharmEasy", "AD-MGCPNP-S" to "magicpin", "VM-FRCHBT-S" to "Freecharge", "JM-MYCLIQ-S" to "Tata CLiQ",
            "AD-TALUXE-P" to "Tata CLiQ Luxury", "VK-QKWLLT-S" to "QuikWallet", "JD-COUPLX-S" to "Coupl", "AX-GYFTRR-S" to "GyFTR",
            "VM-WOOHOO-S" to "Woohoo", "AD-HSQUAR-S" to "Hudle", "JD-PLAYO-S" to "Playo", "VM-LPHILP-P" to "Louis Philippe",
            "AD-APWELL-S" to "Apollo", "JD-SMYTTN-P" to "Smytten", "VM-MYTNEU-P" to "Tata Neu", "AD-TATNEU-S" to "Tata Neu", "JD-MAXMZE-S" to "Maximize", "JD-HMFINE-S" to "MFine", "CP-APLPHR-S" to "Apollo Pharmacy",
            "VM-BIGBKT-S" to "bigbasket", "AD-MYSBIC-S" to "SBI Card", "JD-SHPFAS-S" to "Shipfast", "VM-HOIYTC-S" to "Hoi", "VK-RMATIC-S" to "Routematic", "AD-ADHAAR-G" to "UIDAI (Aadhaar)", "VM-QWKCLR-S" to "Qwikcilver", "JD-PAYRWD-S" to "Pay with Rewards",
            // Logo requests from testers, exactly as they arrived.
            "AX-CKYCR-S" to "CKYC (CERSAI)", "AD-VAAHAN-S" to "Parivahan", "VD-NESLIU-S" to "NeSL", "TX-EAWIGN-S" to "Awign", "TX-MAWIGN-P" to "Awign", "AD-NCHSMS-S" to "National Consumer Helpline",
            "JD-SSLSTP-P" to "Shoppers Stop", "JD-FINVUU-S" to "Finvu", "CP-FOLDMN-S" to "Fold", "JM-TATLUX-S" to "Tata CLiQ Luxury", "AD-AIRMCA-S" to "Airtel", "AD-LOCKER-S" to "DigiLocker",
            "JD-LEVIIN-P" to "Levi's", "AD-CLEDU-P" to "Career Launcher", "AX-IIMCAT-S" to "IIM CAT", "VM-IRSMSA-G" to "Indian Railways",
            "JD-GKKWIK-S" to "GoKwik", "TX-CFMTKT-S" to "ConfirmTkt", "JK-FNPTLS-S" to "Ferns N Petals", "JX-FNPCOM-S" to "Ferns N Petals", "JK-PUCDEL-S" to "Parivahan", "TX-AHLOTP-S" to "Apollo", "AX-APLHLT-P" to "Apollo", "VM-INYKAA-S" to "Nykaa", "AX-SOULST-S" to "The Souled Store", "JD-ENKARO-T" to "EarnKaro",
            "VM-GRABON-S" to "GrabOn", "AD-SNPMNT-S" to "Snapmint", "JD-ZIVAME-S" to "Zivame", "AX-CHALOB-S" to "Chalo", "VM-EDUREK-S" to "Edureka", "JM-COSTAC-P" to "Costa Coffee",
            "VM-BBLITZ-S" to "Blitz", "TX-PLPRKS-S" to "Pine Labs",
            "JK-UNCDMY-T" to "Unacademy", "JX-NEUTTN-S" to "Titan", "CP-CRACKU-S" to "Cracku", "VM-DLYOBJ-S" to "DailyObjects", "AD-AIRDOT-S" to "Airtel", "AD-AIRINF-T" to "Airtel", "JX-VHTPAL-S" to "Vidal Health", "VA-ATOSMS-S" to "Akbar Travels", "JX-BGIL-S" to "Bajaj General Insurance", "AD-REDIFF-S" to "RediffPay", "JM-GAPRRL-P" to "Gap", "JM-IBEARI-P" to "The Bear House", "JD-SMRTBY-S" to "HDFC Bank", "JK-SHEINI-P" to "SHEIN", "VA-FTLCKR-S" to "Foot Locker", "JM-OLXTXN-S" to "OLX", "AX-PYTMPS-S" to "Paytm", "JD-TAGINS-S" to "Tata AIG", "VK-BJAZGI" to "Bajaj Allianz", "AD-TITANS-S" to "Titan", "AX-BSLERI-S" to "Bisleri", "AD-AIRBIL-S" to "Airtel", "AA-AIRDTH-S" to "Airtel", "VA-QNTAMC-S" to "quant Mutual Fund", "AD-GDIGIT-S" to "Digit Insurance", "AD-SBYONO-S" to "SBI", "AX-EXIDEC-S" to "Exide", "BG-QCAMZN-T" to "Amazon", "AD-FLYAIX-S" to "Air India Express", "VM-XATXAM-S" to "XLRI", "VM-ADGIBS-S" to "GIBS Bangalore", "JX-IBPRBI-S" to "IBPS", "VM-ZRODHA-S" to "Zerodha", "JD-ISATHI-G" to "Sanchar Saathi", "TM-MUFGIN-S" to "MUFG Intime", "AX-IIMKOZ-S" to "IIM CAT", "CP-BRGKNG-S" to "Burger King", "JX-SYMSTS-S" to "Symbiosis", "BZ-SOLDUO-S" to "DU SOL",
            // Wider coverage, a few from each sector.
            "VM-TCSION-S" to "TCS", "AD-ECOURT-G" to "eCourts", "JD-LPUIND-S" to "Lovely Professional University", "AX-MYGATE-S" to "MyGate",
            "VM-DHANCO-S" to "Dhan", "JD-RARERB-P" to "Rare Rabbit", "AD-SAUDIA-S" to "Saudia", "VK-KEKAHR-S" to "Keka", "JM-FITPAS-P" to "FITPASS",
        )
        for ((address, name) in expected) assertThat(SenderNames.pretty(address)).isEqualTo(name)
    }

    @Test fun logoKeysComeFromTheBrandName() {
        assertThat(SenderNames.brandKey("VM-HDFCBK-S")).isEqualTo("hdfcbank")
        assertThat(SenderNames.brandKey("JD-SWGTNG-S")).isEqualTo("swiggytoing")
        assertThat(SenderNames.brandKey("VM-ACMEIN-T")).isNull()
        assertThat(SenderNames.brandKey("AX-CKYCR-S")).isEqualTo("ckyccersai")
        assertThat(SenderNames.brandKey("VD-NESLIU-S")).isEqualTo("nesl")
        assertThat(SenderNames.brandKey("TX-EAWIGN-S")).isEqualTo("awign")
        assertThat(SenderNames.brandKey("AD-NCHSMS-S")).isEqualTo("nationalconsumerhelpline")
        assertThat(SenderNames.brandKey("CP-CASHIY-S")).isEqualTo("cashify")
        assertThat(SenderNames.brandKey("JX-PSHVNE-S")).isEqualTo("poshvine")
        assertThat(SenderNames.brandKey("AD-VAAHAN-S")).isEqualTo("parivahan")
        assertThat(SenderNames.brandKey("JD-SSLSTP-P")).isEqualTo("shoppersstop")
        assertThat(SenderNames.brandKey("JD-FINVUU-S")).isEqualTo("finvu")
        assertThat(SenderNames.brandKey("CP-FOLDMN-S")).isEqualTo("fold")
        assertThat(SenderNames.brandKey("JM-TATLUX-S")).isEqualTo("tatacliqluxury")
        assertThat(SenderNames.brandKey("AD-AIRMCA-S")).isEqualTo("airtel")
        assertThat(SenderNames.brandKey("AD-LOCKER-S")).isEqualTo("digilocker")
        assertThat(SenderNames.brandKey("JD-LEVIIN-P")).isEqualTo("levis")
        assertThat(SenderNames.brandKey("AD-CLEDU-P")).isEqualTo("careerlauncher")
        assertThat(SenderNames.brandKey("VM-IRSMSA-G")).isEqualTo("indianrailways")
        assertThat(SenderNames.brandKey("VM-TCSION-S")).isEqualTo("tcs")
        assertThat(SenderNames.brandKey("AX-MYGATE-S")).isEqualTo("mygate")
        assertThat(SenderNames.brandKey("JD-GKKWIK-S")).isEqualTo("gokwik")
        assertThat(SenderNames.brandKey("JX-FNPCOM-S")).isEqualTo("fernsnpetals")
        assertThat(SenderNames.brandKey("TX-CFMTKT-S")).isEqualTo("confirmtkt")
        assertThat(SenderNames.brandKey("TX-AHLOTP-S")).isEqualTo("apollo")
        assertThat(SenderNames.brandKey("VM-INYKAA-S")).isEqualTo("nykaa")
        assertThat(SenderNames.brandKey("AX-SOULST-S")).isEqualTo("thesouledstore")
        assertThat(SenderNames.brandKey("JD-ENKARO-T")).isEqualTo("earnkaro")
        assertThat(SenderNames.brandKey("VM-GRABON-S")).isEqualTo("grabon")
        assertThat(SenderNames.brandKey("JM-COSTAC-P")).isEqualTo("costacoffee")
        assertThat(SenderNames.brandKey("VM-BBLITZ-S")).isEqualTo("blitz")
        assertThat(SenderNames.brandKey("TX-PLPRKS-S")).isEqualTo("pinelabs")
        assertThat(SenderNames.brandKey("CP-CRACKU-S")).isEqualTo("cracku")
        assertThat(SenderNames.brandKey("VM-DLYOBJ-S")).isEqualTo("dailyobjects")
        assertThat(SenderNames.brandKey("JD-DGYTRA-S")).isEqualTo("digiyatra")
    }

    @Test fun jiosCodeNumberIsJio() {
        assertThat(SenderNames.pretty("620021")).isEqualTo("Jio")
        assertThat(SenderNames.brandKey("620021")).isEqualTo("jio")
        // As it reaches the phone: with the carrier's prefix and suffix.
        assertThat(SenderNames.pretty("JK-620021-P")).isEqualTo("Jio") // exactly as on the user's phone
        assertThat(SenderNames.brandKey("JK-620021-P")).isEqualTo("jio")
        assertThat(SenderNames.pretty("JM-620021-S")).isEqualTo("Jio")
        assertThat(SenderNames.brandKey("VK-620021")).isEqualTo("jio")
        assertThat(SenderNames.pretty("JM-620022-S")).isEqualTo("620022")
        assertThat(SenderNames.brandKey("+91620021")).isNull()
    }

    @Test fun aSharedCodeNumberBelongsToNoOne() {
        // 57575711 carries codes from Apple, Uber, Google, Microsoft and more: never one brand's name or logo.
        assertThat(SenderNames.pretty("57575711")).isNull()
        assertThat(SenderNames.brandKey("57575711")).isNull()
        assertThat(SenderNames.logoKey("57575711")).isNull()
    }

    @Test fun ordinaryNumbersNeverBorrowABrand() {
        assertThat(SenderNames.pretty("+919812345678")).isNull()
        assertThat(SenderNames.brandKey("+9157575711")).isNull()
        assertThat(SenderNames.brandKey("9812345678")).isNull()
        assertThat(SenderNames.pretty("hello@example.com")).isNull()
    }

    @Test fun unknownSendersKeepTheirCode() {
        assertThat(SenderNames.pretty("VM-RPCARD-S")).isEqualTo("RPCARD")
        assertThat(SenderNames.pretty("VM-SHPWSE-S")).isEqualTo("Shopwise")
    }

    /** How a business chat's agent ID reaches the message store: Base32, lower case, no padding. */
    private fun encode(id: String): String {
        val alphabet = "abcdefghijklmnopqrstuvwxyz234567"
        val out = StringBuilder()
        var buffer = 0
        var bits = 0
        for (b in id.toByteArray()) {
            buffer = (buffer shl 8) or (b.toInt() and 0xFF)
            bits += 8
            while (bits >= 5) { bits -= 5; out.append(alphabet[(buffer shr bits) and 31]) }
        }
        if (bits > 0) out.append(alphabet[(buffer shl (5 - bits)) and 31])
        return out.toString()
    }

    @Test fun businessChatsAreNamedAfterTheirBusiness() {
        // The tester's inbox showed "m5xw6z3mmvpxaylzl5yg..." and "njuw643qnbsxezk7ob4wu...".
        assertThat(encode("google_pay_x")).startsWith("m5xw6z3mmvpxaylzl5")
        assertThat(encode("jiosphere_x")).startsWith("njuw643qnbsxezk7")
        // What the tester's inbox showed, cut short by the screen, still reads as the business.
        assertThat(SenderNames.pretty("m5xw6z3mmvpxaylzl5yg")).isEqualTo("Google Pay")
        assertThat(SenderNames.pretty("njuw643qnbsxezk7ob4wu")).startsWith("JioSphere")
        val gpay = encode("google_pay_9f3a1c_agent")
        assertThat(SenderNames.rcsAgent(gpay)).isEqualTo("google_pay_9f3a1c_agent")
        assertThat(SenderNames.pretty(gpay)).isEqualTo("Google Pay")
        assertThat(SenderNames.brandKey(gpay)).isEqualTo("googlepay")
        assertThat(SenderNames.isBusiness(gpay)).isTrue()
        assertThat(SenderNames.pretty(encode("jiosphere_rbm_agent"))).isEqualTo("JioSphere")
        assertThat(SenderNames.pretty(encode("woxen_university_7k2p") + "@rbm.goog")).isEqualTo("Woxen University")
    }

    @Test fun businessChatsCarryingTheirShownName() {
        // A tester's Foot Locker chat read "Foot Locker At Goog": Google's form writes "@" as "__AT__" and
        // carries the name the business chose. The address as the phone stored it:
        val footLocker = "MZXW65C7NRXWG23FOJPXCZZZO54XS3TZL5QWOZLOORPV6QKUL5PXEYTNFZTW633HL45V6RTPN52CATDPMNVWK4S7HNPSGNBQGAZDAMQ=@BOT.RCS.GOOGLE.COM"
        assertThat(SenderNames.rcsAgent(footLocker)).isEqualTo("foot_locker_qg9wyyny_agent")
        assertThat(SenderNames.rcsShownName(footLocker)).isEqualTo("Foot Locker")
        assertThat(SenderNames.pretty(footLocker)).isEqualTo("Foot Locker")
        assertThat(SenderNames.isBusiness(footLocker)).isTrue()
        // A shown name that is a brand Yarn knows gets that brand, logo included.
        val hdfc = encode("hd_bank_offers_9x2k_agent__AT__rbm.goog_;_HDFC Bank_;_#400202") + "@bot.rcs.google.com"
        assertThat(SenderNames.pretty(hdfc)).isEqualTo("HDFC Bank")
        assertThat(SenderNames.brandKey(hdfc)).isEqualTo("hdfcbank")
        // Without a shown name, the agent ID alone still drops the "__AT__" part.
        assertThat(SenderNames.pretty(encode("acme_shoes_x7k2_agent__AT__rbm.goog") + "@bot.rcs.google.com")).isEqualTo("Acme Shoes")
    }

    @Test fun businessChatsWhoseAddressCarriesTheirDomain() {
        // A second tester's inbox: the whole agent address, domain included, encoded ("tata_aig_car_in…").
        assertThat(SenderNames.pretty("orqxiyk7mfuwox3dmfzf62loon2xeylomnsv66dlgnvdsx3bm5sw45caojrg2lthn5xwo@rbm.goog")).isEqualTo("Tata AIG")
        assertThat(SenderNames.pretty(encode("jiomart_ej2r1ufx_agent@rbm.goog") + "@rbm.goog")).isEqualTo("JioMart")
        // And an agent ID with capitals.
        assertThat(SenderNames.pretty("k5xxq43fnzpvk3tjozsxe43jor4v6ylhmvxhi@rbm.goog")).isEqualTo("Woxsen University")
    }

    @Test fun businessChatsInEveryShapePhonesStoreThem() {
        val jio = encode("jiomart_ej2r1ufx_agent")
        for (a in listOf(
            "$jio@rbm.goog", jio, "sip:$jio@rbm.goog", "$jio%40rbm.goog", "$jio====@rbm.goog", "$jio.agent@rbm.goog", "${jio}0@rbm.goog",
            encode("jiomart_ej2r1ufx_agent@rbm.goog"), encode("sip:jiomart_ej2r1ufx_agent@rbm.goog") + "@rbm.goog",
            "\u200E$jio@rbm.goog", "\u202A$jio@rbm.goog\u202C", "+$jio@rbm.goog", "<sip:$jio@rbm.goog>", "tel:$jio@rbm.goog", jio.uppercase() + "@RBM.GOOG",
            // Stored as it is, not encoded.
            "jiomart_ej2r1ufx_agent@rbm.goog", "sip:jiomart_ej2r1ufx_agent@rbm.goog",
        )) assertWithMessage(a).that(SenderNames.pretty(a)).isEqualTo("JioMart")
        // Cut short mid-word, the business still reads whole words only.
        assertThat(SenderNames.pretty(encode("woxsen_university_mba_agent").take(30) + "\u0001@rbm.goog")).isEqualTo("Woxsen University")
    }

    @Test fun ordinarySendersAreNotMistakenForBusinessChats() {
        for (a in listOf("VM-HDFCBK-S", "+919812345678", "59039149", "notificationsalerts@example.com", "abcdefghijklmnopqrstu")) {
            assertThat(SenderNames.rcsAgent(a)).isNull()
        }
    }
}
