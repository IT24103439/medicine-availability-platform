-- Starter towns so a pharmacy can be registered before administrators add their own.
-- Reference data only. Administrators maintain the list from here on.

INSERT INTO locality (district_id, name)
SELECT d.id, v.name
FROM (VALUES
    ('Ampara', 'Ampara'), ('Ampara', 'Akkaraipattu'), ('Ampara', 'Kalmunai'),
    ('Anuradhapura', 'Anuradhapura'), ('Anuradhapura', 'Kekirawa'), ('Anuradhapura', 'Medawachchiya'),
    ('Badulla', 'Badulla'), ('Badulla', 'Bandarawela'), ('Badulla', 'Haputale'), ('Badulla', 'Mahiyanganaya'),
    ('Batticaloa', 'Batticaloa'), ('Batticaloa', 'Eravur'), ('Batticaloa', 'Kattankudy'),
    ('Colombo', 'Colombo'), ('Colombo', 'Dehiwala-Mount Lavinia'), ('Colombo', 'Homagama'),
    ('Colombo', 'Kotte'), ('Colombo', 'Maharagama'), ('Colombo', 'Moratuwa'), ('Colombo', 'Nugegoda'),
    ('Colombo', 'Piliyandala'),
    ('Galle', 'Galle'), ('Galle', 'Ambalangoda'), ('Galle', 'Elpitiya'), ('Galle', 'Hikkaduwa'),
    ('Gampaha', 'Gampaha'), ('Gampaha', 'Ja-Ela'), ('Gampaha', 'Kelaniya'), ('Gampaha', 'Minuwangoda'),
    ('Gampaha', 'Negombo'), ('Gampaha', 'Wattala'),
    ('Hambantota', 'Hambantota'), ('Hambantota', 'Ambalantota'), ('Hambantota', 'Tangalle'),
    ('Hambantota', 'Tissamaharama'),
    ('Jaffna', 'Jaffna'), ('Jaffna', 'Chavakachcheri'), ('Jaffna', 'Point Pedro'),
    ('Kalutara', 'Kalutara'), ('Kalutara', 'Aluthgama'), ('Kalutara', 'Beruwala'), ('Kalutara', 'Horana'),
    ('Kalutara', 'Panadura'),
    ('Kandy', 'Kandy'), ('Kandy', 'Gampola'), ('Kandy', 'Nawalapitiya'),
    ('Kegalle', 'Kegalle'), ('Kegalle', 'Mawanella'), ('Kegalle', 'Warakapola'),
    ('Kilinochchi', 'Kilinochchi'),
    ('Kurunegala', 'Kurunegala'), ('Kurunegala', 'Kuliyapitiya'), ('Kurunegala', 'Narammala'),
    ('Kurunegala', 'Pannala'),
    ('Mannar', 'Mannar'),
    ('Matale', 'Matale'), ('Matale', 'Dambulla'), ('Matale', 'Galewela'),
    ('Matara', 'Matara'), ('Matara', 'Akuressa'), ('Matara', 'Dikwella'), ('Matara', 'Weligama'),
    ('Monaragala', 'Monaragala'), ('Monaragala', 'Bibile'), ('Monaragala', 'Wellawaya'),
    ('Mullaitivu', 'Mullaitivu'),
    ('Nuwara Eliya', 'Nuwara Eliya'), ('Nuwara Eliya', 'Hatton'), ('Nuwara Eliya', 'Talawakele'),
    ('Polonnaruwa', 'Polonnaruwa'), ('Polonnaruwa', 'Hingurakgoda'),
    ('Puttalam', 'Puttalam'), ('Puttalam', 'Chilaw'), ('Puttalam', 'Wennappuwa'),
    ('Ratnapura', 'Ratnapura'), ('Ratnapura', 'Balangoda'), ('Ratnapura', 'Embilipitiya'),
    ('Trincomalee', 'Trincomalee'), ('Trincomalee', 'Kinniya'),
    ('Vavuniya', 'Vavuniya')
) AS v (district_name, name)
JOIN district d ON d.name = v.district_name;
