// Đường dẫn: lib/Source/api/Login/Register_DTO.dart

class RegisterRequest {
  String email;
  String password;
  String fullName;
  String phoneNumber;
  String identityNumber; // CCCD / CMND
  String dateOfBirth;    // yyyy-MM-dd – thẻ thông minh cần
  String hometown;       // quê quán – ghi lên thẻ
  String photoBase64;    // Ảnh chân dung – được ghi lên thẻ khi cấp

  RegisterRequest({
    required this.email,
    required this.password,
    required this.fullName,
    required this.phoneNumber,
    required this.identityNumber,
    required this.dateOfBirth,
    required this.hometown,
    required this.photoBase64,
  });

  // Ép dữ liệu thành JSON để bắn xuống Backend
  Map<String, dynamic> toJson() => {
    "email": email,
    "password": password,
    "fullName": fullName,
    "phoneNumber": phoneNumber,
    "identityNumber": identityNumber,
    "dateOfBirth": dateOfBirth,
    "hometown": hometown,
    "photoBase64": photoBase64,
  };
}