package applet;

import javacard.framework.*;

/**
 * APPLET THẺ CƯ DÂN KHU TRỌ.
 * Chỉ điều phối: mỗi APDU được chuyển lần lượt cho các ChucNang, chức năng nào nhận INS thì
 * tự kiểm tra quyền (PIN / phiên Admin / chữ ký server) rồi xử lý. Xem ChucNang để biết sơ đồ lớp.
 */
public class MainApplet extends Applet {

	private final BaoMat baoMat;
	private final MaPin maPin;
	private final ThanhToan thanhToan;
	private final ChucNang[] chucNang;

	public static void install(byte[] bArray, short bOffset, byte bLength) {
		new MainApplet().register();
	}

	private MainApplet() {
		byte[] defaultPin = {'2', '7', '0', '3'};
		baoMat = new BaoMat();
		maPin = new MaPin(baoMat, defaultPin, (short) 0, (short) 4);
		thanhToan = new ThanhToan(baoMat, maPin);
		chucNang = new ChucNang[] {
				baoMat,
				maPin,
				new ThongTinThue(baoMat, maPin),
				new RaVaoRSA(baoMat, maPin),
				thanhToan
		};
	}

	public void deselect() {
		for (short i = 0; i < chucNang.length; i++) chucNang[i].khiRutThe();
	}

	public void process(APDU apdu) {
		if (selectingApplet()) return;
		byte[] buffer = apdu.getBuffer();
		if (buffer[ISO7816.OFFSET_CLA] != 0x00) ISOException.throwIt(ISO7816.SW_CLA_NOT_SUPPORTED);
		byte ins = buffer[ISO7816.OFFSET_INS];

		if (ins == Config.INS_GET_STATUS) {
			// state(1) | pinTries(1) | txCounter(2)
			buffer[0] = baoMat.state();
			buffer[1] = maPin.triesRemaining();
			Util.setShort(buffer, (short) 2, thanhToan.txCounter());
			apdu.setOutgoingAndSend((short) 0, (short) 4);
			return;
		}
		for (short i = 0; i < chucNang.length; i++) {
			if (chucNang[i].xuLy(apdu, ins)) return;
		}
		ISOException.throwIt(ISO7816.SW_INS_NOT_SUPPORTED);
	}
}
