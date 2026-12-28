-- Lets users and community owners hide their social links from other
-- signed-in users. Signed-out visitors never receive them.
ALTER TABLE users ADD COLUMN show_social_links BOOLEAN DEFAULT TRUE NOT NULL;
ALTER TABLE communities ADD COLUMN show_social_links BOOLEAN DEFAULT TRUE NOT NULL;
